package cu.idp.keycloak.ciba;

import java.time.Instant;
import java.util.Collections;

import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

import org.jboss.logging.Logger;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.OAuth2DeviceCodeModel;
import org.keycloak.models.OAuth2DeviceTokenStoreProvider;
import org.keycloak.models.RealmModel;
import org.keycloak.protocol.oidc.grants.ciba.channel.CIBAAuthenticationRequest;

/**
 * Endpoint de LABORATORIO para aprobar/denegar solicitudes CIBA pendientes.
 *
 * <p>Rutas (bajo {@code /realms/{realm}/ciba-lab/}):</p>
 * <ul>
 *   <li>GET {@code pending/{authReqId}} → datos de la solicitud o 404.</li>
 *   <li>POST {@code approve/{authReqId}} → aprueba y devuelve {@code {"status":"SUCCEED"}}.</li>
 *   <li>POST {@code deny/{authReqId}} → deniega y devuelve {@code {"status":"FAILED"}}.</li>
 * </ul>
 *
 * <p>{@code {authReqId}} acepta tres formas: el {@code auth_req_id} completo que
 * devuelve Keycloak (JWE con puntos), el {@code authResultId} (user code interno) o
 * el {@code requestId} (id del JWT). El JWE se resuelve deserializándolo con
 * {@link CIBAAuthenticationRequest#deserialize}.</p>
 *
 * <p>La transición de estado usa el mecanismo real de Keycloak 17.0.1, el mismo del
 * endpoint de callback del canal HTTP: el estado vive en el
 * {@link OAuth2DeviceTokenStoreProvider} (device code indexado por requestId, user
 * code = authResultId). Aprobar es {@code store.approve(realm, authResultId, ...)} y
 * denegar es {@code store.deny(realm, authResultId)}. Con eso, el polling del token
 * endpoint deja de devolver {@code authorization_pending} y entrega los tokens, o
 * devuelve {@code access_denied} si fue denegada.</p>
 *
 * <p>ADVERTENCIA: endpoint de laboratorio SIN autenticación fuerte. Quien conozca un
 * auth_req_id puede aprobar la solicitud. No apto para producción; úsalo solo en el
 * laboratorio local de idp-apk.</p>
 */
public class LabCibaResource {

    private static final Logger logger = Logger.getLogger(LabCibaResource.class);

    private final KeycloakSession session;
    private final RealmModel realm;

    public LabCibaResource(KeycloakSession session) {
        this.session = session;
        this.realm = session.getContext().getRealm();
    }

    /** Lista las solicitudes pendientes: simula la entrega push al dispositivo del ciudadano. */
    @GET
    @Path("pending")
    @Produces(MediaType.APPLICATION_JSON)
    public Response pendingList() {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (LabCibaStore.Pending p : LabCibaStore.listPending()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("{")
                    .append("\"authReqId\":\"").append(esc(p.authResultId)).append("\",")
                    .append("\"authResultId\":\"").append(esc(p.authResultId)).append("\",")
                    .append("\"user\":").append(p.username != null ? "\"" + esc(p.username) + "\"" : "null").append(",")
                    .append("\"bindingMessage\":").append(p.bindingMessage != null ? "\"" + esc(p.bindingMessage) + "\"" : "null").append(",")
                    .append("\"clientId\":").append(p.clientId != null ? "\"" + esc(p.clientId) + "\"" : "null").append(",")
                    .append("\"status\":\"PENDING\",")
                    .append("\"expiresAt\":").append(p.expiresAtEpochSeconds > 0 ? "\"" + Instant.ofEpochSecond(p.expiresAtEpochSeconds).toString() + "\"" : "null")
                    .append("}");
        }
        sb.append("]");
        return json(Response.Status.OK, sb.toString());
    }

    @GET
    @Path("pending/{authReqId}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response pending(@PathParam("authReqId") String authReqId) {
        Resolved resolved = resolve(authReqId);
        if (resolved == null) {
            return json(Response.Status.NOT_FOUND, "{\"error\":\"not_found\"}");
        }
        OAuth2DeviceCodeModel deviceCode = deviceCode(resolved);
        if (deviceCode == null && resolved.pending == null) {
            return json(Response.Status.NOT_FOUND, "{\"error\":\"not_found\"}");
        }
        String status = statusOf(resolved, deviceCode);
        String user = resolved.pending != null ? resolved.pending.username : null;
        String bindingMessage = resolved.pending != null ? resolved.pending.bindingMessage : null;
        long expiresAt = resolved.pending != null ? resolved.pending.expiresAtEpochSeconds
                : (deviceCode != null ? deviceCode.getExpiration() : 0L);

        String body = "{"
                + "\"authReqId\":\"" + esc(resolved.requestId != null ? resolved.requestId : resolved.authResultId) + "\","
                + "\"authResultId\":\"" + esc(resolved.authResultId) + "\","
                + "\"user\":" + (user != null ? "\"" + esc(user) + "\"" : "null") + ","
                + "\"bindingMessage\":" + (bindingMessage != null ? "\"" + esc(bindingMessage) + "\"" : "null") + ","
                + "\"status\":\"" + status + "\","
                + "\"expiresAt\":" + (expiresAt > 0 ? "\"" + Instant.ofEpochSecond(expiresAt).toString() + "\"" : "null")
                + "}";
        return json(Response.Status.OK, body);
    }

    @POST
    @Path("approve/{authReqId}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response approve(@PathParam("authReqId") String authReqId) {
        Resolved resolved = resolve(authReqId);
        if (resolved == null || resolved.authResultId == null) {
            return json(Response.Status.NOT_FOUND, "{\"error\":\"not_found\"}");
        }
        OAuth2DeviceTokenStoreProvider store = session.getProvider(OAuth2DeviceTokenStoreProvider.class);
        OAuth2DeviceCodeModel deviceCode = store.getByUserCode(realm, resolved.authResultId);
        if (deviceCode == null) {
            return json(Response.Status.NOT_FOUND, "{\"error\":\"not_found\"}");
        }
        if (!deviceCode.isPending()) {
            return json(Response.Status.CONFLICT,
                    "{\"status\":\"" + statusOf(resolved, deviceCode) + "\",\"error\":\"not_pending\"}");
        }
        // Mismo mecanismo que BackchannelAuthenticationCallbackEndpoint.approveRequest:
        // approve(realm, userCode=authResultId, userSessionId, additionalParams).
        boolean approved = store.approve(realm, resolved.authResultId, "lab-ciba", Collections.emptyMap());
        if (!approved) {
            return json(Response.Status.CONFLICT, "{\"status\":\"PENDING\",\"error\":\"approve_failed\"}");
        }
        if (resolved.pending != null) {
            resolved.pending.status = LabCibaStore.LabStatus.SUCCEED;
        }
        logger.infof("CIBA lab: solicitud APROBADA authResultId=%s user=%s",
                resolved.authResultId, resolved.pending != null ? resolved.pending.username : "?");
        return json(Response.Status.OK, "{\"status\":\"SUCCEED\"}");
    }

    @POST
    @Path("deny/{authReqId}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response deny(@PathParam("authReqId") String authReqId) {
        Resolved resolved = resolve(authReqId);
        if (resolved == null || resolved.authResultId == null) {
            return json(Response.Status.NOT_FOUND, "{\"error\":\"not_found\"}");
        }
        OAuth2DeviceTokenStoreProvider store = session.getProvider(OAuth2DeviceTokenStoreProvider.class);
        OAuth2DeviceCodeModel deviceCode = store.getByUserCode(realm, resolved.authResultId);
        if (deviceCode == null) {
            return json(Response.Status.NOT_FOUND, "{\"error\":\"not_found\"}");
        }
        if (!deviceCode.isPending()) {
            return json(Response.Status.CONFLICT,
                    "{\"status\":\"" + statusOf(resolved, deviceCode) + "\",\"error\":\"not_pending\"}");
        }
        boolean denied = store.deny(realm, resolved.authResultId);
        if (!denied) {
            return json(Response.Status.CONFLICT, "{\"status\":\"PENDING\",\"error\":\"deny_failed\"}");
        }
        if (resolved.pending != null) {
            resolved.pending.status = LabCibaStore.LabStatus.FAILED;
        }
        logger.infof("CIBA lab: solicitud DENEGADA authResultId=%s user=%s",
                resolved.authResultId, resolved.pending != null ? resolved.pending.username : "?");
        return json(Response.Status.OK, "{\"status\":\"FAILED\"}");
    }

    // ------------------------------------------------------------------
    // Resolución de identificadores y estado
    // ------------------------------------------------------------------

    private static final class Resolved {
        String authResultId;
        String requestId;
        LabCibaStore.Pending pending;
    }

    private Resolved resolve(String authReqIdParam) {
        if (authReqIdParam == null || authReqIdParam.isEmpty()) {
            return null;
        }
        Resolved resolved = new Resolved();

        if (authReqIdParam.contains(".")) {
            // auth_req_id completo (JWE): deserializar para obtener los ids internos.
            try {
                CIBAAuthenticationRequest request = CIBAAuthenticationRequest.deserialize(session, authReqIdParam);
                resolved.authResultId = request.getAuthResultId();
                resolved.requestId = request.getId();
            } catch (Exception e) {
                logger.debugf("CIBA lab: authReqId con puntos no deserializable: %s", e.getMessage());
                return null;
            }
        } else {
            resolved.authResultId = authReqIdParam;
            resolved.requestId = authReqIdParam;
        }

        resolved.pending = LabCibaStore.find(resolved.authResultId);
        if (resolved.pending == null && resolved.requestId != null) {
            resolved.pending = LabCibaStore.find(resolved.requestId);
        }
        if (resolved.pending != null) {
            resolved.authResultId = resolved.pending.authResultId;
            resolved.requestId = resolved.pending.requestId;
            return resolved;
        }

        // Sin registro local (p. ej. tras reiniciar Keycloak): el estado de Keycloak
        // sigue siendo la fuente autoritativa si el parámetro es el authResultId.
        OAuth2DeviceTokenStoreProvider store = session.getProvider(OAuth2DeviceTokenStoreProvider.class);
        if (store.getByUserCode(realm, resolved.authResultId) != null) {
            return resolved;
        }
        if (resolved.requestId != null && store.getByDeviceCode(realm, resolved.requestId) != null
                && resolved.authResultId != null) {
            return resolved;
        }
        return null;
    }

    private OAuth2DeviceCodeModel deviceCode(Resolved resolved) {
        OAuth2DeviceTokenStoreProvider store = session.getProvider(OAuth2DeviceTokenStoreProvider.class);
        if (resolved.authResultId != null) {
            OAuth2DeviceCodeModel byUserCode = store.getByUserCode(realm, resolved.authResultId);
            if (byUserCode != null) {
                return byUserCode;
            }
        }
        if (resolved.requestId != null) {
            return store.getByDeviceCode(realm, resolved.requestId);
        }
        return null;
    }

    private String statusOf(Resolved resolved, OAuth2DeviceCodeModel deviceCode) {
        if (deviceCode != null) {
            if (deviceCode.isDenied()) {
                return "FAILED";
            }
            if (deviceCode.isPending()) {
                return "PENDING";
            }
            return "SUCCEED";
        }
        return resolved.pending != null ? resolved.pending.status.name() : "PENDING";
    }

    private Response json(Response.Status status, String body) {
        return Response.status(status).type(MediaType.APPLICATION_JSON).entity(body).build();
    }

    private static String esc(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}
