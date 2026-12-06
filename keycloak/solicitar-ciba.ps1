# solicitar-ciba.ps1 - Simula el SERVICIO que pide una aprobacion CIBA.
#
# Uso (desde la raiz del repo idp-apk, con la APK en modo escucha en el Caso 5):
#   powershell -ExecutionPolicy Bypass -File .\keycloak\solicitar-ciba.ps1
#   powershell -ExecutionPolicy Bypass -File .\keycloak\solicitar-ciba.ps1 -Mensaje "Autorizar el tramite 123"
#
# Flujo: pide la aprobacion por el canal trasero (cliente apk-ciba), espera la
# decision en el telefono y recoge los tokens por sondeo. Al aprobar, muestra
# el sub/azp del token y el userinfo: la sesion es del ciudadano, obtenida sin
# que el ciudadano tecleara credenciales en este servicio.

param(
    [string]$Mensaje = "Autorizar acceso al servicio de laboratorio",
    [string]$Usuario = "ciudadano"
)

$ErrorActionPreference = 'Stop'
$BaseUrl = 'http://localhost:8080'
$Realm = 'idp'

$discovery = Invoke-RestMethod -Uri "$BaseUrl/realms/$Realm/.well-known/openid-configuration"
$basic = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes('apk-ciba:ciba-secret'))
$headers = @{ Authorization = "Basic $basic" }

Write-Host "Pidiendo aprobacion CIBA para '$Usuario': $Mensaje"
$auth = Invoke-RestMethod -Method Post -Uri $discovery.backchannel_authentication_endpoint `
    -Headers $headers -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ scope = 'openid profile email'; login_hint = $Usuario; binding_message = $Mensaje }

$authReqId = $auth.auth_req_id
$interval = [int]$auth.interval
if ($interval -lt 1) { $interval = 5 }
$expiresIn = [int]$auth.expires_in
Write-Host "auth_req_id recibido. La solicitud aparece en la APK (Caso 5). Sondeando cada ${interval}s (caduca en ${expiresIn}s)..."

$limite = (Get-Date).AddSeconds($expiresIn)
while ((Get-Date) -lt $limite) {
    Start-Sleep -Seconds $interval
    try {
        $token = Invoke-RestMethod -Method Post -Uri $discovery.token_endpoint `
            -Headers $headers -ContentType 'application/x-www-form-urlencoded' `
            -Body @{ grant_type = 'urn:openid:params:grant-type:ciba'; auth_req_id = $authReqId }
        Write-Host "`nAPROBADO. Tokens recibidos por el servicio:"
        $payload = $token.access_token.Split('.')[1].Replace('-', '+').Replace('_', '/')
        while ($payload.Length % 4) { $payload += '=' }
        $claims = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($payload)) | ConvertFrom-Json
        Write-Host "  sub (persona): $($claims.sub)"
        Write-Host "  azp (servicio): $($claims.azp)"
        Write-Host "  acr: $($claims.acr)  scope: $($claims.scope)"
        $ui = Invoke-RestMethod -Uri $discovery.userinfo_endpoint -Headers @{ Authorization = "Bearer $($token.access_token)" }
        Write-Host "  userinfo: $($ui.name) ($($ui.preferred_username)), CI $($ui.ci)"
        Write-Host "`nEl ciudadano aprobo en su telefono sin teclear credenciales en este servicio."
        exit 0
    } catch {
        $err = $_.ErrorDetails.Message
        if ($err -match 'authorization_pending') {
            Write-Host "  esperando decision en el telefono..."
        } elseif ($err -match 'slow_down') {
            $interval += 5
            Write-Host "  slow_down: intervalo a ${interval}s"
        } elseif ($err -match 'access_denied') {
            Write-Host "`nDENEGADO por el ciudadano (access_denied)."
            exit 1
        } elseif ($err -match 'expired_token') {
            Write-Host "`nLa solicitud caduco sin decision (expired_token)."
            exit 1
        } else {
            throw "Error inesperado en el sondeo: $err"
        }
    }
}
Write-Host "`nLa solicitud caduco sin decision."
exit 1
