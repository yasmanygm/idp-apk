# idp-apk

Proyecto de laboratorio: IdP con Keycloak 17 y APK Android integrada.

## Paso 1: Keycloak 17 + PostgreSQL en Docker

Requisitos: Docker y Docker Compose.

```bash
docker compose up -d
```

- Consola de administración: http://localhost:8080/admin
- Usuario administrador: `admin` / `admin`
- Base de datos: PostgreSQL 15 (contenedor `idp-postgres`).

### Persistencia

Todas las configuraciones persisten en volúmenes Docker con nombre:

| Volumen | Contenido |
|---|---|
| `postgres-data` | Base de datos: realms, clientes, usuarios, flujos, sesiones |
| `keycloak-providers` | Proveedores SPI (JAR) de Keycloak |
| `keycloak-themes` | Temas personalizados de Keycloak |

- `docker compose down` para los contenedores **sin** borrar los volúmenes:
  al volver a levantar, todo sigue como estaba.
- `docker compose down -v` borra también los volúmenes (reinicio desde cero).
- Respaldo de la base de datos:
  `docker exec idp-postgres pg_dump -U keycloak keycloak > respaldo.sql`

### Notas

- Keycloak 17 (distribución Quarkus) no usa el prefijo `/auth` por defecto;
  las rutas son `http://localhost:8080/realms/<realm>/...`.
- Modo `start-dev`: HTTP sin TLS, pensado solo para laboratorio local.
