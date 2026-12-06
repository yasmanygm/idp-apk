# Fija post.logout.redirect.uris del cliente apk por API y muestra el resultado.
$ErrorActionPreference = "Stop"
$base = "http://localhost:8080"

$token = (Invoke-RestMethod -Method Post -Uri "$base/realms/master/protocol/openid-connect/token" -Body @{
    grant_type = "password"; client_id = "admin-cli"; username = "admin"; password = "admin"
}).access_token
$h = @{ Authorization = "Bearer $token" }

$clientes = Invoke-RestMethod -Uri "$base/admin/realms/idp/clients?clientId=apk" -Headers $h
$apk = $clientes[0]
Write-Host "Atributos antes:"
$apk.attributes | ConvertTo-Json

if (-not $apk.attributes) { $apk | Add-Member -NotePropertyName attributes -NotePropertyValue ([pscustomobject]@{}) }
$apk.attributes | Add-Member -NotePropertyName "post.logout.redirect.uris" -NotePropertyValue "cu.idp.apk:/oauth2callback" -Force

Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/clients/$($apk.id)" -Headers $h -ContentType "application/json" -Body ($apk | ConvertTo-Json -Depth 10)

$ver = (Invoke-RestMethod -Uri "$base/admin/realms/idp/clients?clientId=apk" -Headers $h)[0]
Write-Host "`nAtributos despues:"
$ver.attributes | ConvertTo-Json
Write-Host "`nOK: post.logout.redirect.uris fijado."
