package cu.idp.keycloak.ciba;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Almacén en memoria de solicitudes CIBA pendientes para el canal de LABORATORIO.
 *
 * <p>ADVERTENCIA: esto es código de laboratorio para el Caso 7 de idp-apk. No es apto
 * para producción: el estado vive en memoria del proceso, no sobrevive a reinicios ni
 * funciona en clúster, y la aprobación no exige autenticación fuerte del usuario.</p>
 *
 * <p>El estado autoritativo de la solicitud CIBA lo mantiene Keycloak en su
 * {@code OAuth2DeviceTokenStoreProvider} (device code + user code). Este almacén solo
 * guarda los datos de presentación (usuario, binding message, expiración) para que el
 * endpoint de laboratorio pueda mostrarlos y resolver el identificador recibido.</p>
 */
public final class LabCibaStore {

    public enum LabStatus {
        PENDING,
        SUCCEED,
        FAILED
    }

    public static final class Pending {
        public final String authResultId;
        public final String requestId;
        public final String userId;
        public final String username;
        public final String bindingMessage;
        public final String clientId;
        public final String scope;
        public final long expiresAtEpochSeconds;
        public volatile LabStatus status = LabStatus.PENDING;

        Pending(String authResultId, String requestId, String userId, String username,
                String bindingMessage, String clientId, String scope, long expiresAtEpochSeconds) {
            this.authResultId = authResultId;
            this.requestId = requestId;
            this.userId = userId;
            this.username = username;
            this.bindingMessage = bindingMessage;
            this.clientId = clientId;
            this.scope = scope;
            this.expiresAtEpochSeconds = expiresAtEpochSeconds;
        }
    }

    private static final Map<String, Pending> BY_AUTH_RESULT_ID = new ConcurrentHashMap<>();
    private static final Map<String, Pending> BY_REQUEST_ID = new ConcurrentHashMap<>();

    private LabCibaStore() {
    }

    public static Pending register(String authResultId, String requestId, String userId, String username,
                                   String bindingMessage, String clientId, String scope, long expiresAtEpochSeconds) {
        Pending pending = new Pending(authResultId, requestId, userId, username, bindingMessage, clientId, scope,
                expiresAtEpochSeconds);
        BY_AUTH_RESULT_ID.put(authResultId, pending);
        if (requestId != null) {
            BY_REQUEST_ID.put(requestId, pending);
        }
        return pending;
    }

    /** Lista las solicitudes pendientes no expiradas (simula el canal push). */
    public static java.util.List<Pending> listPending() {
        java.util.List<Pending> out = new java.util.ArrayList<>();
        long now = System.currentTimeMillis() / 1000L;
        for (Pending p : BY_AUTH_RESULT_ID.values()) {
            if (p.status == LabStatus.PENDING && (p.expiresAtEpochSeconds <= 0 || p.expiresAtEpochSeconds > now)) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Busca por authResultId (user code) o por requestId (id del JWT / device code).
     * Devuelve null si no existe o si ya expiró.
     */
    public static Pending find(String authResultIdOrRequestId) {
        if (authResultIdOrRequestId == null) {
            return null;
        }
        Pending pending = BY_AUTH_RESULT_ID.get(authResultIdOrRequestId);
        if (pending == null) {
            pending = BY_REQUEST_ID.get(authResultIdOrRequestId);
        }
        if (pending != null && pending.expiresAtEpochSeconds > 0
                && pending.expiresAtEpochSeconds < System.currentTimeMillis() / 1000L) {
            BY_AUTH_RESULT_ID.remove(pending.authResultId);
            if (pending.requestId != null) {
                BY_REQUEST_ID.remove(pending.requestId);
            }
            return null;
        }
        return pending;
    }
}
