# Caso 10 — WebView embebido [NO RECOMENDADO]

Anti-ejemplo: la app controla la página de login y puede leer lo tecleado;
rompe passkeys, SSO y la confianza del navegador. Google bloquea OAuth en
WebViews desde 2021 (`disallowed_useragent`). Comparar con el Caso 1.
