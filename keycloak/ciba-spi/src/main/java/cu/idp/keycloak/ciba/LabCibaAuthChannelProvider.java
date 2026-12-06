package cu.idp.keycloak.ciba;

import org.jboss.logging.Logger;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.UserModel;
import org.keycloak.protocol.oidc.grants.ciba.channel.AuthenticationChannelProvider;
import org.keycloak.protocol.oidc.grants.ciba.channel.CIBAAuthenticationRequest;

/**
 * Canal de autenticación CIBA de LABORATORIO para Keycloak 17.0.1.
 *
 * <p>En 17.0.1 el SPI se llama {@code ciba-auth-channel} y la interfaz es
 * {@link AuthenticationChannelProvider} (en versiones posteriores se renombró a
 * CibaAuthChannelProvider). El endpoint de backchannel obtiene el proveedor con
 * {@code session.getProvider(AuthenticationChannelProvider.class)}, es decir, el
 * proveedor por defecto del SPI, configurable al arrancar con
 * {@code --spi-ciba-auth-channel--provider=lab-ciba-channel}.</p>
 *
 * <p>Este proveedor NO autentica a nadie: registra la solicitud como pendiente en
 * {@link LabCibaStore} y devuelve {@code true} para que Keycloak almacene el device
 * code y entregue el {@code auth_req_id} al cliente. La aprobación o denegación llega
 * después por el endpoint de laboratorio {@code /realms/{realm}/ciba-lab/}, que
 * transiciona el estado real de Keycloak con
 * {@code OAuth2DeviceTokenStoreProvider.approve/deny}.</p>
 *
 * <p>ADVERTENCIA: canal de laboratorio, no apto para producción. Un canal real debe
 * enviar la solicitud a un dispositivo de autenticación del usuario (push, app móvil,
 * etc.) y solo aprobar tras autenticar al usuario en ese dispositivo.</p>
 */
public class LabCibaAuthChannelProvider implements AuthenticationChannelProvider {

    private static final Logger logger = Logger.getLogger(LabCibaAuthChannelProvider.class);

    private final KeycloakSession session;

    public LabCibaAuthChannelProvider(KeycloakSession session) {
        this.session = session;
    }

    @Override
    public boolean requestAuthentication(CIBAAuthenticationRequest request, String infoUsedByAuthenticator) {
        UserModel user = request.getUser();
        String username = user != null ? user.getUsername() : infoUsedByAuthenticator;
        String userId = user != null ? user.getId() : request.getSubject();
        String clientId = request.getClient() != null ? request.getClient().getClientId() : request.getIssuedFor();

        LabCibaStore.register(
                request.getAuthResultId(),
                request.getId(),
                userId,
                username,
                request.getBindingMessage(),
                clientId,
                request.getScope(),
                request.getExp());

        logger.infof("CIBA lab: solicitud pendiente registrada authResultId=%s requestId=%s user=%s client=%s bindingMessage=%s exp=%d",
                request.getAuthResultId(), request.getId(), username, clientId, request.getBindingMessage(), request.getExp());

        // true = el canal aceptó la solicitud; Keycloak almacena el device code y
        // responde auth_req_id. La aprobación llega por el endpoint de laboratorio.
        return true;
    }

    @Override
    public void close() {
        // Nada que liberar: el estado vive en LabCibaStore (memoria del proceso).
    }
}
