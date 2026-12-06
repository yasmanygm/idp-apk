# Aplica el flujo browser-webauthn al realm idp (Keycloak 17.0.1)
# Uso: powershell -ExecutionPolicy Bypass -File .\keycloak\aplicar-webauthn.ps1
$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080'
$token = (Invoke-RestMethod -Method Post -Uri "$base/realms/master/protocol/openid-connect/token" -Body @{grant_type='password';client_id='admin-cli';username='admin';password='admin'}).access_token
$h = @{Authorization = "Bearer $token"}

# 1) Copiar el flujo browser -> browser-webauthn (si no existe)
$flows = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows" -Headers $h
if (-not ($flows | Where-Object { $_.alias -eq 'browser-webauthn' })) {
    Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/flows/browser/copy" -Headers $h -ContentType 'application/json' -Body '{"newName":"browser-webauthn"}' | Out-Null
    Write-Host 'Flujo browser-webauthn creado'
} else { Write-Host 'El flujo browser-webauthn ya existe' }

# 2) Añadir WebAuthn Passwordless como alternativa en el subflujo forms
$execs = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h
if (-not ($execs | Where-Object { $_.providerId -eq 'webauthn-authenticator-passwordless' })) {
    Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions/execution" -Headers $h -ContentType 'application/json' -Body '{"provider":"webauthn-authenticator-passwordless"}' | Out-Null
    Write-Host 'WebAuthn Passwordless añadido al flujo'
} else { Write-Host 'WebAuthn Passwordless ya estaba en el flujo' }

# 2b) Usuario/contraseña y WebAuthn deben ser ALTERNATIVE para que el login ofrezca elegir
$execs = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h
foreach ($provId in @('auth-username-password-form','webauthn-authenticator-passwordless')) {
    $ex = $execs | Where-Object { $_.providerId -eq $provId }
    if ($ex -and $ex.requirement -ne 'ALTERNATIVE') {
        $ex.requirement = 'ALTERNATIVE'
        Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h -ContentType 'application/json' -Body ($ex | ConvertTo-Json -Depth 5) | Out-Null
        Write-Host "$provId -> ALTERNATIVE"
    }
}

# 2c) Quitar el subflujo Conditional OTP de forms: en 17.0.1 su condición
# "user configured" se evalúa sin usuario identificado y provoca NPE
$execs = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h
foreach ($ex in ($execs | Where-Object { $_.authenticationFlow -and $_.level -eq 0 -and $_.displayName -like '*Conditional OTP*' })) {
    Invoke-RestMethod -Method Delete -Uri "$base/admin/realms/idp/authentication/executions/$($ex.id)" -Headers $h | Out-Null
    Write-Host "Subflujo condicional eliminado: $($ex.displayName)"
}

# 2d) WebAuthn primero: el flujo muestra su página y el navegador ofrece la credencial
$execs = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h
$wa = $execs | Where-Object { $_.providerId -eq 'webauthn-authenticator-passwordless' }
if ($wa) {
    1..3 | ForEach-Object {
        Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/executions/$($wa.id)/raise-priority" -Headers $h | Out-Null
    }
    Write-Host 'WebAuthn Passwordless movido a la primera posición'
}

# 2e) Estructura válida en 17.0.1: Username Form REQUIRED + subflujo CONDITIONAL con las alternativas
# (REQUIRED y ALTERNATIVE en el mismo nivel hacen que Keycloak ignore las alternativas)
$execs = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h
foreach ($ex in ($execs | Where-Object { $_.providerId -in @('auth-username-form','webauthn-authenticator-passwordless','auth-username-password-form') -and $_.level -eq 0 })) {
    Invoke-RestMethod -Method Delete -Uri "$base/admin/realms/idp/authentication/executions/$($ex.id)" -Headers $h | Out-Null
}
if (-not ($execs | Where-Object { $_.displayName -eq 'browser-webauthn alternativas' })) {
    Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions/flow" -Headers $h -ContentType 'application/json' -Body '{"alias":"browser-webauthn alternativas","type":"basic-flow","provider":"registration-page-form","description":"WebAuthn o contrasena"}' | Out-Null
    Write-Host 'Subflujo de alternativas creado'
}
Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions/execution" -Headers $h -ContentType 'application/json' -Body '{"provider":"auth-username-form"}' | Out-Null
$execs = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h
$uf = $execs | Where-Object { $_.providerId -eq 'auth-username-form' }
$uf.requirement = 'REQUIRED'
Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h -ContentType 'application/json' -Body ($uf | ConvertTo-Json -Depth 5) | Out-Null
1..5 | ForEach-Object { Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/executions/$($uf.id)/raise-priority" -Headers $h | Out-Null }
$sub = $execs | Where-Object { $_.displayName -eq 'browser-webauthn alternativas' }
if ($sub.requirement -ne 'CONDITIONAL') {
    $sub.requirement = 'CONDITIONAL'
    Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20forms/executions" -Headers $h -ContentType 'application/json' -Body ($sub | ConvertTo-Json -Depth 5) | Out-Null
}
$alts = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20alternativas/executions" -Headers $h
foreach ($provId in @('webauthn-authenticator-passwordless','auth-username-password-form')) {
    if (-not ($alts | Where-Object { $_.providerId -eq $provId })) {
        Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20alternativas/executions/execution" -Headers $h -ContentType 'application/json' -Body (@{provider=$provId} | ConvertTo-Json) | Out-Null
    }
}
$alts = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20alternativas/executions" -Headers $h
foreach ($ex in $alts) {
    if ($ex.requirement -ne 'ALTERNATIVE') {
        $ex.requirement = 'ALTERNATIVE'
        Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/authentication/flows/browser-webauthn%20alternativas/executions" -Headers $h -ContentType 'application/json' -Body ($ex | ConvertTo-Json -Depth 5) | Out-Null
    }
}
Write-Host 'Estructura: Username Form REQUIRED + alternativas (WebAuthn, contrasena)'

# 3) Activar la acción requerida de registro WebAuthn Passwordless
$ras = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/required-actions" -Headers $h
$ra = $ras | Where-Object { $_.providerId -eq 'webauthn-register-passwordless' }
if ($ra) {
    $ra.enabled = $true
    Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/authentication/required-actions/$($ra.alias)" -Headers $h -ContentType 'application/json' -Body ($ra | ConvertTo-Json -Depth 5) | Out-Null
    Write-Host "Acción requerida $($ra.alias) activada"
} else {
    # En 17.0.1 las acciones WebAuthn vienen sin registrar: se registran por API
    Invoke-RestMethod -Method Post -Uri "$base/admin/realms/idp/authentication/register-required-action" -Headers $h -ContentType 'application/json' -Body '{"providerId":"webauthn-register-passwordless"}' | Out-Null
    $ras = Invoke-RestMethod -Uri "$base/admin/realms/idp/authentication/required-actions" -Headers $h
    $ra = $ras | Where-Object { $_.providerId -eq 'webauthn-register-passwordless' }
    $ra.enabled = $true
    Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp/authentication/required-actions/$($ra.alias)" -Headers $h -ContentType 'application/json' -Body ($ra | ConvertTo-Json -Depth 5) | Out-Null
    Write-Host "Acción requerida $($ra.alias) registrada y activada"
}

# 4) Política WebAuthn Passwordless (la importación del realm en 17.0.1 no la aplica: se pone por API)
# Se actualiza la representación completa del realm (el PUT parcial no aplica estos campos en 17.0.1)
$realm = Invoke-RestMethod -Uri "$base/admin/realms/idp" -Headers $h
$realm.webAuthnPolicyPasswordlessRpEntityName = 'IdP Laboratorio'
$realm.webAuthnPolicyPasswordlessSignatureAlgorithms = @('ES256','RS256')
$realm.webAuthnPolicyPasswordlessRpId = 'localhost'
$realm.webAuthnPolicyPasswordlessAttestationConveyancePreference = 'none'
$realm.webAuthnPolicyPasswordlessAuthenticatorAttachment = 'platform'
$realm.webAuthnPolicyPasswordlessRequireResidentKey = 'Yes'
$realm.webAuthnPolicyPasswordlessUserVerificationRequirement = 'required'
$realm.webAuthnPolicyPasswordlessCreateTimeout = 0
$realm.webAuthnPolicyPasswordlessAvoidSameAuthenticatorRegister = $false
$realm.webAuthnPolicyPasswordlessAcceptableAaguids = @()
Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp" -Headers $h -ContentType 'application/json' -Body ($realm | ConvertTo-Json -Depth 10) | Out-Null
Write-Host 'Política WebAuthn Passwordless aplicada (UV required, resident key, rpId localhost)'

# 5) Enlazar el flujo como flujo de navegador del realm
Invoke-RestMethod -Method Put -Uri "$base/admin/realms/idp" -Headers $h -ContentType 'application/json' -Body '{"browserFlow":"browser-webauthn"}' | Out-Null
Write-Host 'browserFlow = browser-webauthn. Caso 2 listo para probar.'
