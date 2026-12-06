package cu.idp.keycloak.ciba;

import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.protocol.oidc.grants.ciba.channel.AuthenticationChannelProvider;
import org.keycloak.protocol.oidc.grants.ciba.channel.AuthenticationChannelProviderFactory;

/**
 * Factory del canal CIBA de laboratorio. Id de proveedor: {@code lab-ciba-channel}.
 *
 * <p>Para que Keycloak lo seleccione, debe ser el proveedor por defecto del SPI
 * {@code ciba-auth-channel}: arranque con
 * {@code --spi-ciba-auth-channel--provider=lab-ciba-channel} (el endpoint de
 * backchannel usa {@code session.getProvider(AuthenticationChannelProvider.class)}
 * sin id, y con dos factories registradas el defecto no es determinista sin esa
 * configuración).</p>
 */
public class LabCibaAuthChannelProviderFactory implements AuthenticationChannelProviderFactory {

    public static final String PROVIDER_ID = "lab-ciba-channel";

    @Override
    public AuthenticationChannelProvider create(KeycloakSession session) {
        return new LabCibaAuthChannelProvider(session);
    }

    @Override
    public void init(Config.Scope config) {
        // Sin configuración: el canal de laboratorio no llama a ningún servicio externo.
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
    }

    @Override
    public void close() {
    }

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    /**
     * Prioridad alta para ser el proveedor por defecto del SPI: el endpoint de
     * backchannel usa getProvider(Class) sin id y, entre factories con el mismo
     * orden, Keycloak puede quedarse con el canal HTTP integrado.
     */
    @Override
    public int order() {
        return 1000;
    }
}
