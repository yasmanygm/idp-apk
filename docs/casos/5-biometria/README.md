# Caso 5 — Desbloqueo local con biometría

Tras el Caso 1, los tokens se guardan cifrados (EncryptedSharedPreferences
sobre Android Keystore, AES-256-GCM). `BiometricPrompt` desbloquea su uso
localmente; la biometría no viaja al IdP ni sustituye al login.
