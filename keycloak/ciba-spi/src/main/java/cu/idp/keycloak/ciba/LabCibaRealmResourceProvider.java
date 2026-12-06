package cu.idp.keycloak.ciba;

import org.keycloak.models.KeycloakSession;
import org.keycloak.services.resource.RealmResourceProvider;

/**
 * Expone {@link LabCibaResource} bajo {@code /realms/{realm}/ciba-lab/}.
 * El id de la factory ({@code ciba-lab}) es el segmento de ruta.
 */
public class LabCibaRealmResourceProvider implements RealmResourceProvider {

    private final KeycloakSession session;

    public LabCibaRealmResourceProvider(KeycloakSession session) {
        this.session = session;
    }

    @Override
    public Object getResource() {
        return new LabCibaResource(session);
    }

    @Override
    public void close() {
    }
}
