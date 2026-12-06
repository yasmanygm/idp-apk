# tramite-pago.ps1 - Ejemplo de tramite con pago aprobado por CIBA.
#
# Simula un servicio de tramites (la laptop): crea un tramite con importe,
# pide la aprobacion del ciudadano por CIBA y solo marca el tramite como
# PAGADO si el ciudadano aprueba en su telefono viendo el importe exacto.
# Si deniega, el tramite queda CANCELADO y no se cobra nada.
#
# Uso (desde la raiz del repo idp-apk, con la APK en escucha en el Caso 5):
#   powershell -ExecutionPolicy Bypass -File .\keycloak\tramite-pago.ps1
#   powershell -ExecutionPolicy Bypass -File .\keycloak\tramite-pago.ps1 -Concepto "Renovacion de licencia de conduccion" -Importe 25.00

param(
    [string]$Concepto = "Renovacion de licencia de conduccion",
    [decimal]$Importe = 25.00,
    [string]$Ciudadano = "ciudadano"
)

$ErrorActionPreference = 'Stop'
$BaseUrl = 'http://localhost:8080'
$Realm = 'idp'

$tramiteId = "TRM-" + (Get-Random -Minimum 100000 -Maximum 999999)
$importeTxt = $Importe.ToString('0.00', [Globalization.CultureInfo]::InvariantCulture)

Write-Host "=================================================="
Write-Host " SERVICIO DE TRAMITES (simulado en la laptop)"
Write-Host "=================================================="
Write-Host " Tramite:  $tramiteId"
Write-Host " Concepto: $Concepto"
Write-Host " Importe:  $importeTxt"
Write-Host " Ciudadano: $Ciudadano"
Write-Host " Estado:   PENDIENTE DE APROBACION"
Write-Host "=================================================="
Write-Host ""
Write-Host "Este servicio no pide contrasenas. Pide la aprobacion"
Write-Host "del ciudadano en su telefono (CIBA)..."
Write-Host ""

$discovery = Invoke-RestMethod -Uri "$BaseUrl/realms/$Realm/.well-known/openid-configuration"
$basic = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes('apk-ciba:ciba-secret'))
$headers = @{ Authorization = "Basic $basic" }

# Keycloak 17 limita binding_message a caracteres basicos sin espacios ni
# puntos: viaja el codigo del tramite y el importe en centavos; la APK lo
# presenta legible al ciudadano.
$centavos = [int][Math]::Round($Importe * 100)
$binding = "PAGO-$tramiteId-$centavos"
$auth = Invoke-RestMethod -Method Post -Uri $discovery.backchannel_authentication_endpoint `
    -Headers $headers -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ scope = 'openid profile email'; login_hint = $Ciudadano; binding_message = $binding }

$authReqId = $auth.auth_req_id
$interval = [int]$auth.interval
if ($interval -lt 1) { $interval = 5 }
$expiresIn = [int]$auth.expires_in
Write-Host "Solicitud enviada al telefono del ciudadano:"
Write-Host "  Pagar $importeTxt por el tramite $tramiteId ($Concepto)"
Write-Host "Esperando su decision (sondeo cada ${interval}s, caduca en ${expiresIn}s)..."

$limite = (Get-Date).AddSeconds($expiresIn)
while ((Get-Date) -lt $limite) {
    Start-Sleep -Seconds $interval
    try {
        $token = Invoke-RestMethod -Method Post -Uri $discovery.token_endpoint `
            -Headers $headers -ContentType 'application/x-www-form-urlencoded' `
            -Body @{ grant_type = 'urn:openid:params:grant-type:ciba'; auth_req_id = $authReqId }

        $ui = Invoke-RestMethod -Uri $discovery.userinfo_endpoint `
            -Headers @{ Authorization = "Bearer $($token.access_token)" }

        Write-Host ""
        Write-Host "=================================================="
        Write-Host " APROBADO POR EL CIUDADANO EN SU TELEFONO"
        Write-Host "=================================================="
        Write-Host " Tramite:  $tramiteId"
        Write-Host " Concepto: $Concepto"
        Write-Host " Importe:  $importeTxt"
        Write-Host " Pagador:  $($ui.name) (CI $($ui.ci))"
        Write-Host " Estado:   PAGADO"
        Write-Host "=================================================="
        Write-Host "El ciudadano aprobo viendo el importe exacto, sin"
        Write-Host "teclear credenciales en este servicio. El token CIBA"
        Write-Host "es la evidencia de su aprobacion."
        exit 0
    } catch {
        $err = $_.ErrorDetails.Message
        if ($err -match 'authorization_pending') {
            Write-Host "  esperando decision..."
        } elseif ($err -match 'slow_down') {
            $interval += 5
        } elseif ($err -match 'access_denied') {
            Write-Host ""
            Write-Host "=================================================="
            Write-Host " DENEGADO POR EL CIUDADANO"
            Write-Host "=================================================="
            Write-Host " Tramite:  $tramiteId"
            Write-Host " Estado:   CANCELADO (no se cobro nada)"
            Write-Host "=================================================="
            exit 1
        } elseif ($err -match 'expired_token') {
            Write-Host "`nLa solicitud caduco sin decision. Tramite $tramiteId sigue PENDIENTE."
            exit 1
        } else {
            throw "Error inesperado: $err"
        }
    }
}
Write-Host "`nLa solicitud caduco sin decision. Tramite $tramiteId sigue PENDIENTE."
exit 1
