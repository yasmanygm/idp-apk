# Keycloak 17.0.1 con la feature declarativa de User Profile compilada en la imagen.
# En 17.0.x las features de build-time no siempre se aplican solo con --features en
# start-dev; compilarlas en la imagen garantiza que Realm Settings -> User Profile aparezca.
FROM quay.io/keycloak/keycloak:17.0.1
RUN /opt/keycloak/bin/kc.sh build --features=declarative-user-profile
