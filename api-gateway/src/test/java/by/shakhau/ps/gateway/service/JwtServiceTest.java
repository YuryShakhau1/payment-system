package by.shakhau.ps.gateway.service;

import by.shakhau.ps.core.component.JwtParser;
import by.shakhau.ps.core.service.model.TokenPayload;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtServiceTest {

    @Mock
    private JwtDecoder keycloakJwtDecoder;

    @Mock
    private JwtParser jwtParser;

    @Mock
    private SecurityProps securityProps;

    private JwtService jwtService;
    private PrivateKey privateKey;

    @BeforeEach
    void setUp() throws NoSuchAlgorithmException {
        KeyPair keyPair = generateKeyPair();
        privateKey = keyPair.getPrivate();
        String publicKeyContent = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(keyPair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        when(securityProps.getPublicKeyContent()).thenReturn(publicKeyContent);
        jwtService = new JwtService(keycloakJwtDecoder, jwtParser, securityProps);
    }

    @Test
    @DisplayName("Локальный токен: возвращает payload с userId, sessionId и ролями")
    void validateAndParse_whenLocalTokenValid_shouldReturnTokenPayload() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String token = localToken(userId.toString(), sessionId.toString(),
                List.of("ROLE_USER", "ROLE_ADMIN"), futureDate());
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNotNull();
        assertThat(payload.userId()).isEqualTo(userId);
        assertThat(payload.sessionId()).isEqualTo(sessionId);
        assertThat(payload.roles()).containsExactly("ROLE_USER", "ROLE_ADMIN");
    }

    @Test
    @DisplayName("Локальный токен: не обращается к keycloak-декодеру")
    void validateAndParse_whenLocalToken_shouldNotUseKeycloakDecoder() {
        // given
        UUID userId = UUID.randomUUID();
        String token = localToken(userId.toString(), UUID.randomUUID().toString(),
                List.of("ROLE_USER"), futureDate());
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        jwtService.validateAndParse(token);

        // then
        verify(keycloakJwtDecoder, never()).decode(anyString());
    }

    @Test
    @DisplayName("Локальный токен: возвращает null для истёкшего токена")
    void validateAndParse_whenLocalTokenExpired_shouldReturnNull() {
        // given
        String token = localToken(UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                List.of("ROLE_USER"), new Date(System.currentTimeMillis() - 60_000L));
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Локальный токен: при отсутствии ролей возвращает пустой список")
    void validateAndParse_whenLocalTokenHasNoRoles_shouldReturnEmptyRoles() {
        // given
        UUID userId = UUID.randomUUID();
        String token = localToken(userId.toString(), UUID.randomUUID().toString(), null, futureDate());
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNotNull();
        assertThat(payload.roles()).isEmpty();
    }

    @Test
    @DisplayName("Локальный токен: возвращает null при отсутствии session_id")
    void validateAndParse_whenLocalTokenHasNoSessionId_shouldReturnNull() {
        // given
        String token = localToken(UUID.randomUUID().toString(), null,
                List.of("ROLE_USER"), futureDate());
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Локальный токен: возвращает null при невалидном subject")
    void validateAndParse_whenLocalTokenHasInvalidSubject_shouldReturnNull() {
        // given
        String token = localToken("not-a-uuid", UUID.randomUUID().toString(),
                List.of("ROLE_USER"), futureDate());
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Локальный токен: возвращает null, если подпись не совпадает с ключом")
    void validateAndParse_whenTokenSignedByAnotherKey_shouldReturnNull() throws NoSuchAlgorithmException {
        // given
        String token = localTokenSignedBy(generateKeyPair().getPrivate());
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Локальный токен: возвращает null для повреждённого токена")
    void validateAndParse_whenTokenMalformed_shouldReturnNull() {
        // given
        String token = "not-a-valid-token";
        when(jwtParser.isKeycloakToken(token)).thenReturn(false);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Claims: возвращает null для токена с невалидной подписью")
    void getClaims_whenTokenInvalid_shouldReturnNull() {
        // when
        Claims claims = jwtService.getClaims("invalid-token");

        // then
        assertThat(claims).isNull();
    }

    @Test
    @DisplayName("Keycloak-токен: маппит subject, детерминированный sessionId и роли")
    void validateAndParse_whenKeycloakToken_shouldMapSubjectSessionAndRoles() {
        // given
        UUID userId = UUID.randomUUID();
        String token = "keycloak-token";
        Jwt jwt = keycloakJwt(userId.toString(), "keycloak-session",
                Map.of("roles", List.of("user", "ROLE_ADMIN")));
        when(jwtParser.isKeycloakToken(token)).thenReturn(true);
        when(keycloakJwtDecoder.decode(token)).thenReturn(jwt);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNotNull();
        assertThat(payload.userId()).isEqualTo(userId);
        assertThat(payload.sessionId()).isEqualTo(
                UUID.nameUUIDFromBytes("keycloak-session".getBytes(StandardCharsets.UTF_8)));
        assertThat(payload.roles()).containsExactly("ROLE_user", "ROLE_ADMIN");
    }

    @Test
    @DisplayName("Keycloak-токен: без sid генерирует случайный sessionId")
    void validateAndParse_whenKeycloakTokenHasNoSid_shouldGenerateRandomSessionId() {
        // given
        UUID userId = UUID.randomUUID();
        String token = "keycloak-token";
        Jwt jwt = keycloakJwt(userId.toString(), null,
                Map.of("roles", List.of("ROLE_USER")));
        when(jwtParser.isKeycloakToken(token)).thenReturn(true);
        when(keycloakJwtDecoder.decode(token)).thenReturn(jwt);

        // when
        TokenPayload firstPayload = jwtService.validateAndParse(token);
        TokenPayload secondPayload = jwtService.validateAndParse(token);

        // then
        assertThat(firstPayload).isNotNull();
        assertThat(firstPayload.sessionId()).isNotNull();
        assertThat(firstPayload.sessionId()).isNotEqualTo(secondPayload.sessionId());
    }

    @Test
    @DisplayName("Keycloak-токен: возвращает null, если декодер выбросил исключение")
    void validateAndParse_whenKeycloakDecoderThrows_shouldReturnNull() {
        // given
        String token = "invalid-keycloak-token";
        when(jwtParser.isKeycloakToken(token)).thenReturn(true);
        when(keycloakJwtDecoder.decode(token)).thenThrow(new JwtException("invalid token"));

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Keycloak-токен: возвращает null при невалидном subject")
    void validateAndParse_whenKeycloakTokenHasInvalidSubject_shouldReturnNull() {
        // given
        String token = "keycloak-token";
        Jwt jwt = keycloakJwt("not-a-uuid", "sid", Map.of("roles", List.of("ROLE_USER")));
        when(jwtParser.isKeycloakToken(token)).thenReturn(true);
        when(keycloakJwtDecoder.decode(token)).thenReturn(jwt);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNull();
    }

    @Test
    @DisplayName("Keycloak-токен: без realm_access возвращает пустые роли")
    void validateAndParse_whenKeycloakTokenHasNoRealmAccess_shouldReturnEmptyRoles() {
        // given
        UUID userId = UUID.randomUUID();
        String token = "keycloak-token";
        Jwt jwt = keycloakJwt(userId.toString(), "sid", null);
        when(jwtParser.isKeycloakToken(token)).thenReturn(true);
        when(keycloakJwtDecoder.decode(token)).thenReturn(jwt);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNotNull();
        assertThat(payload.roles()).isEmpty();
    }

    @Test
    @DisplayName("Keycloak-токен: если roles не список, возвращает пустые роли")
    void validateAndParse_whenKeycloakRolesNotList_shouldReturnEmptyRoles() {
        // given
        UUID userId = UUID.randomUUID();
        String token = "keycloak-token";
        Jwt jwt = keycloakJwt(userId.toString(), "sid", Map.of("roles", "ROLE_USER"));
        when(jwtParser.isKeycloakToken(token)).thenReturn(true);
        when(keycloakJwtDecoder.decode(token)).thenReturn(jwt);

        // when
        TokenPayload payload = jwtService.validateAndParse(token);

        // then
        assertThat(payload).isNotNull();
        assertThat(payload.roles()).isEmpty();
    }

    @Test
    @DisplayName("Конструктор: выбрасывает IllegalStateException при невалидном публичном ключе")
    void constructor_whenPublicKeyInvalid_shouldThrowIllegalStateException() {
        // given
        SecurityProps invalidProps = org.mockito.Mockito.mock(SecurityProps.class);
        when(invalidProps.getPublicKeyContent()).thenReturn("not-a-public-key");

        // when
        assertThatThrownBy(() -> new JwtService(keycloakJwtDecoder, jwtParser, invalidProps))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Could not parse public RSA key");

        // then
        assertThat(privateKey).isNotNull();
    }

    private KeyPair generateKeyPair() throws NoSuchAlgorithmException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048);
        return keyPairGenerator.generateKeyPair();
    }

    private String localToken(String subject, String sessionId, List<String> roles, Date expiration) {
        return localTokenSignedBy(privateKey, subject, sessionId, roles, expiration);
    }

    private String localTokenSignedBy(PrivateKey signingKey) {
        return localTokenSignedBy(signingKey, UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), List.of("ROLE_USER"), futureDate());
    }

    private String localTokenSignedBy(
            PrivateKey signingKey, String subject, String sessionId, List<String> roles, Date expiration) {
        var builder = Jwts.builder()
                .subject(subject)
                .issuedAt(new Date())
                .expiration(expiration);
        if (sessionId != null) {
            builder.claim("session_id", sessionId);
        }
        if (roles != null) {
            builder.claim("roles", roles);
        }
        return builder.signWith(signingKey, Jwts.SIG.RS256).compact();
    }

    private Jwt keycloakJwt(String subject, String sid, Map<String, Object> realmAccess) {
        Jwt.Builder builder = Jwt.withTokenValue("keycloak-token")
                .header("alg", "RS256")
                .subject(subject);
        if (sid != null) {
            builder.claim("sid", sid);
        }
        if (realmAccess != null) {
            builder.claim("realm_access", realmAccess);
        }
        return builder.build();
    }

    private Date futureDate() {
        return new Date(System.currentTimeMillis() + 3_600_000L);
    }
}
