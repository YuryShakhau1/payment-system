package by.shakhau.ps.gateway.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;

class KeyCloakDecoderConfigTest {

    @Test
    @DisplayName("Keycloak: создаёт JwtDecoder на основе JWK Set URI и issuer URI")
    void keycloakJwtDecoder_whenUrisProvided_shouldCreateNimbusJwtDecoder() {
        // given
        KeyCloakDecoderConfig keyCloakDecoderConfig = new KeyCloakDecoderConfig();
        String jwkSetUri = "https://keycloak.example.com/realms/shop-app/protocol/openid-connect/certs";
        String issuerUri = "https://keycloak.example.com/realms/shop-app";

        // when
        JwtDecoder jwtDecoder = keyCloakDecoderConfig.keycloakJwtDecoder(jwkSetUri, issuerUri);

        // then
        assertThat(jwtDecoder).isInstanceOf(NimbusJwtDecoder.class);
    }
}
