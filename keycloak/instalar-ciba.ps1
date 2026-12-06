# instalar-ciba.ps1 - Instala el canal CIBA de LABORATORIO en el Keycloak 17.0.1 de idp-apk.
#
# Uso: ejecutar desde la raiz del repo idp-apk (donde esta docker-compose.yml):
#   powershell -ExecutionPolicy Bypass -File .\keycloak\instalar-ciba.ps1
#
# Que hace:
#   1. Copia idp-ciba-channel-1.0.0.jar al contenedor idp-keycloak (/opt/keycloak/providers,
#      volumen keycloak-providers, persiste entre recreaciones).
#   2. Asegura que el comando de arranque selecciona el canal de laboratorio como
#      proveedor por defecto del SPI ciba-auth-channel
#      (--spi-ciba-auth-channel--provider=lab-ciba-channel). En 17.0.1 el endpoint de
#      backchannel usa session.getProvider(AuthenticationChannelProvider.class), es
#      decir el proveedor por defecto; sin este argumento compite con el canal HTTP
#      integrado (ciba-http-auth-channel).
#   3. Recrea el servicio keycloak y espera a que el discovery responda.
#   4. Verifica el discovery (backchannel_authentication_endpoint) y asegura por API
#      admin que el cliente apk-ciba tiene oidc.ciba.grant.enabled=true.
#   5. Prueba de humo de extremo a extremo: crea una solicitud CIBA para el usuario
#      ciudadano, la consulta en /ciba-lab/pending, la deniega y comprueba que el
#      polling devuelve access_denied. Deja el laboratorio limpio.
#
# ADVERTENCIA: el endpoint /ciba-lab/ aprueba sin autenticacion fuerte. Es solo para
# el laboratorio local; no exponer este Keycloak a redes no confiables con este JAR.

$ErrorActionPreference = 'Stop'

$RepoRoot = (Get-Location).Path
$ComposeFile = Join-Path $RepoRoot 'docker-compose.yml'
$JarLocal = Join-Path $RepoRoot 'keycloak\ciba-spi\idp-ciba-channel-1.0.0.jar'
$BaseUrl = 'http://localhost:8080'
$Realm = 'idp'
$AdminUser = 'admin'
$AdminPassword = 'admin'

if (-not (Test-Path $ComposeFile)) { throw "No se encontro docker-compose.yml en $RepoRoot. Ejecuta el script desde la raiz del repo idp-apk." }
if (-not (Test-Path $JarLocal)) { throw "No se encontro el JAR en $JarLocal." }

Write-Host '== 1. Copiando el JAR al contenedor idp-keycloak =='
docker cp $JarLocal idp-keycloak:/opt/keycloak/providers/idp-ciba-channel-1.0.0.jar
if ($LASTEXITCODE -ne 0) { throw 'docker cp fallo. ¿Esta el contenedor idp-keycloak en marcha? (docker compose up -d)' }

Write-Host '== 2. Seleccionando el canal lab-ciba-channel en el arranque =='
$compose = Get-Content $ComposeFile -Raw
if ($compose -notmatch 'spi-ciba-auth-channel--provider=lab-ciba-channel') {
    $compose = $compose -replace 'start-dev --features=declarative-user-profile',
        'start-dev --features=declarative-user-profile --spi-ciba-auth-channel--provider=lab-ciba-channel'
    Set-Content -Path $ComposeFile -Value $compose -Encoding UTF8
    Write-Host 'docker-compose.yml actualizado con --spi-ciba-auth-channel--provider=lab-ciba-channel'
} else {
    Write-Host 'El comando ya selecciona lab-ciba-channel.'
}

Write-Host '== 3. Recreando Keycloak y esperando el discovery =='
docker compose up -d --force-recreate keycloak
if ($LASTEXITCODE -ne 0) { throw 'docker compose up fallo.' }

$discovery = $null
for ($i = 0; $i -lt 60; $i++) {
    try {
        $discovery = Invoke-RestMethod -Uri "$BaseUrl/realms/$Realm/.well-known/openid-configuration" -TimeoutSec 5
        break
    } catch {
        Start-Sleep -Seconds 2
    }
}
if ($null -eq $discovery) { throw 'Keycloak no respondio el discovery tras 120 s. Revisa: docker compose logs keycloak' }
if (-not $discovery.backchannel_authentication_endpoint) {
    throw 'El discovery no anuncia backchannel_authentication_endpoint. Revisa que la feature CIBA este activa y el realm importado.'
}
Write-Host "Discovery OK. backchannel_authentication_endpoint = $($discovery.backchannel_authentication_endpoint)"

Write-Host '== 4. Asegurando oidc.ciba.grant.enabled=true en apk-ciba (API admin) =='
$tokenResponse = Invoke-RestMethod -Method Post -Uri "$BaseUrl/realms/master/protocol/openid-connect/token" `
    -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ grant_type = 'password'; client_id = 'admin-cli'; username = $AdminUser; password = $AdminPassword }
$headers = @{ Authorization = "Bearer $($tokenResponse.access_token)" }

$clients = Invoke-RestMethod -Uri "$BaseUrl/admin/realms/$Realm/clients?clientId=apk-ciba" -Headers $headers
if (-not $clients -or $clients.Count -eq 0) { throw 'Cliente apk-ciba no encontrado en el realm idp.' }
$client = Invoke-RestMethod -Uri "$BaseUrl/admin/realms/$Realm/clients/$($clients[0].id)" -Headers $headers
if ($client.attributes.'oidc.ciba.grant.enabled' -ne 'true') {
    $client.attributes | Add-Member -NotePropertyName 'oidc.ciba.grant.enabled' -NotePropertyValue 'true' -Force
    $body = $client | ConvertTo-Json -Depth 10
    Invoke-RestMethod -Method Put -Uri "$BaseUrl/admin/realms/$Realm/clients/$($clients[0].id)" `
        -Headers $headers -ContentType 'application/json' -Body $body | Out-Null
    Write-Host 'Atributo oidc.ciba.grant.enabled=true aplicado a apk-ciba.'
} else {
    Write-Host 'apk-ciba ya tenia oidc.ciba.grant.enabled=true.'
}

Write-Host '== 5. Prueba de humo CIBA de extremo a extremo =='
$basic = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes('apk-ciba:ciba-secret'))
$cibaHeaders = @{ Authorization = "Basic $basic" }

$authResponse = Invoke-RestMethod -Method Post -Uri $discovery.backchannel_authentication_endpoint `
    -Headers $cibaHeaders -ContentType 'application/x-www-form-urlencoded' `
    -Body @{ scope = 'openid profile'; login_hint = 'ciudadano'; binding_message = 'LAB-CASO7' }
$authReqId = $authResponse.auth_req_id
if (-not $authReqId) { throw 'La solicitud CIBA no devolvio auth_req_id.' }
Write-Host "auth_req_id recibido (expires_in=$($authResponse.expires_in), interval=$($authResponse.interval))."

$pending = Invoke-RestMethod -Uri "$BaseUrl/realms/$Realm/ciba-lab/pending/$authReqId"
Write-Host "pending -> user=$($pending.user) bindingMessage=$($pending.bindingMessage) status=$($pending.status) expiresAt=$($pending.expiresAt)"
if ($pending.status -ne 'PENDING') { throw "Se esperaba status PENDING y llego $($pending.status)." }

$deny = Invoke-RestMethod -Method Post -Uri "$BaseUrl/realms/$Realm/ciba-lab/deny/$authReqId"
Write-Host "deny -> status=$($deny.status)"
if ($deny.status -ne 'FAILED') { throw "Se esperaba status FAILED y llego $($deny.status)." }

Start-Sleep -Seconds 6
try {
    Invoke-RestMethod -Method Post -Uri $discovery.token_endpoint `
        -Headers $cibaHeaders -ContentType 'application/x-www-form-urlencoded' `
        -Body @{ grant_type = 'urn:openid:params:grant-type:ciba'; auth_req_id = $authReqId } | Out-Null
    throw 'El polling debio devolver access_denied y no lo hizo.'
} catch {
    $err = $_.ErrorDetails.Message
    if ($err -match 'access_denied') {
        Write-Host 'polling -> access_denied (correcto tras denegar).'
    } else {
        throw "El polling devolvio un error inesperado: $err"
    }
}

Write-Host ''
Write-Host 'Canal CIBA de laboratorio instalado y verificado.'
Write-Host 'Para probar el Caso 7 con la APK: inicia la solicitud CIBA en la app y aprueba con:'
Write-Host "  POST $BaseUrl/realms/$Realm/ciba-lab/approve/<auth_req_id>"
Write-Host "  GET  $BaseUrl/realms/$Realm/ciba-lab/pending/<auth_req_id>"
