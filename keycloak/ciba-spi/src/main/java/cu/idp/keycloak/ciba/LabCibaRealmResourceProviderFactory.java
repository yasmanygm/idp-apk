package cu.idp.keycloak.ciba;

import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.services.resource.RealmResourceProvider;
import org.keycloak.services.resource.RealmResourceProviderFactory;

/**
 * Factory del recurso de laboratorio CIBA. El id {@code ciba-lab} define la ruta
 * {@code /realms/{realm}/ciba-lab/}.
 */
public class LabCibaRealmResourceProviderFactory implements RealmResourceProviderFactory {

    public static final String PROVIDER_ID = "ciba-lab";

    @Override
    public RealmResourceProvider create(KeycloakSession session) {
        return new LabCibaRealmResourceProvider(session);
    }

    @Override
    public void init(Config.Scope config) {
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
}
