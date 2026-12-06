# idp-apk

Proyecto de laboratorio: IdP con Keycloak 17 y APK Android integrada.

## Paso 1: Keycloak 17 + PostgreSQL en Docker

Requisitos: Docker y Docker Compose.

```bash
docker compose up -d
```

- Consola de administración: http://localhost:8080/admin
- Usuario administrador: `admin` / `admin`
- Base de datos: PostgreSQL 15 (contenedor `idp-postgres`), datos en el volumen `postgres-data`.

Notas:

- Keycloak 17 (distribución Quarkus) no usa el prefijo `/auth` por defecto;
  las rutas son `http://localhost:8080/realms/<realm>/...`.
- Modo `start-dev`: HTTP sin TLS, pensado solo para laboratorio local.
- Parar: `docker compose down`. Borrar también los datos: `docker compose down -v`.
