package by.shakhau.ps.auth.integration;

import by.shakhau.ps.auth.messaging.consumer.UserCreatedConsumer;
import by.shakhau.ps.auth.messaging.consumer.UserCreationFailedConsumer;
import by.shakhau.ps.auth.messaging.consumer.UserStatusUpdatedConsumer;
import by.shakhau.ps.auth.messaging.consumer.UserUpdatedConsumer;
import by.shakhau.ps.auth.messaging.producer.RegisteredUserCredentialsProducer;
import by.shakhau.ps.auth.model.UserCredential;
import by.shakhau.ps.auth.repository.UserCredentialRepository;
import by.shakhau.ps.auth.service.impl.JwtService;
import by.shakhau.ps.auth.service.impl.ServerSessionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AuthControllerKeycloakIT {

    private static final String REALM = "/realms/shop-app";
    private static final String OPENID_PATH = REALM + "/protocol/openid-connect";
    private static final String TOKEN_PATH = OPENID_PATH + "/token";
    private static final String CERTS_PATH = OPENID_PATH + "/certs";
    private static final String KEY_ID = "test-key-id";
    private static final String TEST_EMAIL = "john.doe@example.com";

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:18-alpine")
                    .withDatabaseName("test-db")
                    .withUsername("test-user")
                    .withPassword("test-password");

    @Container
    static final GenericContainer<?> redis =
            new GenericContainer<>("redis:8.8-alpine")
                    .withExposedPorts(6379);

    private static final WireMockServer keycloak;
    private static final KeyPair keyPair;
    private static final String wireMockBaseUrl;
    private static final String issuer;

    static {
        postgres.start();
        redis.start();

        keycloak = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        keycloak.start();

        wireMockBaseUrl = "http://localhost:" + keycloak.port();
        issuer = wireMockBaseUrl + REALM;
        keyPair = generateRsaKeyPair();
    }

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserCreatedConsumer userCreatedConsumer;

    @MockitoBean
    private UserCreationFailedConsumer userCreationFailedConsumer;

    @MockitoBean
    private UserUpdatedConsumer userUpdatedConsumer;

    @MockitoBean
    private UserStatusUpdatedConsumer userStatusUpdatedConsumer;

    @MockitoBean
    private RegisteredUserCredentialsProducer registeredUserCredentialsProducer;

    @Autowired
    private UserCredentialRepository userCredentialRepository;

    @Autowired
    private ServerSessionService serverSessionService;

    @Autowired
    private ObjectMapper objectMapper;

    @LocalServerPort
    private int port;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        userCredentialRepository.deleteAll();
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .build();
        keycloak.resetAll();
        stubJwks();
    }

    @AfterAll
    static void stopWireMock() {
        keycloak.stop();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);

        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");

        registry.add("spring.security.key-cloak.internal-domain", () -> wireMockBaseUrl);
        registry.add("spring.security.key-cloak.client-id", () -> "shop-ui");

        registry.add("spring.security.oauth2.resource-server.jwt.jwk-set-uri",
                () -> wireMockBaseUrl + CERTS_PATH);
        registry.add("spring.security.oauth2.resource-server.jwt.issuer-uri", () -> issuer);
    }

    @Test
    @DisplayName("Keycloak callback в cookie-режиме: возвращает токены в cookie и регистрирует пользователя")
    void keycloakCallback_whenCookieMode_shouldReturnTokenCookiesAndRegisterUser() throws Exception {
        // given
        UUID userId = UUID.randomUUID();
        String accessToken = accessToken(userId);
        String refreshToken = refreshToken();
        stubTokenEndpoint(accessToken, refreshToken);

        // when
        webTestClient.post()
                .uri("/auth/keycloak/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(callbackRequest("cookie"))
                .exchange()
                .expectStatus().isNoContent()
                .expectCookie().valueEquals("accessToken", accessToken)
                .expectCookie().httpOnly("accessToken", true)
                .expectCookie().secure("accessToken", true)
                .expectCookie().path("accessToken", "/")
                .expectCookie().maxAge("accessToken", Duration.ofSeconds(900))
                .expectCookie().valueEquals("refreshToken", refreshToken)
                .expectCookie().httpOnly("refreshToken", true)
                .expectCookie().secure("refreshToken", true)
                .expectCookie().path("refreshToken", "/auth/token/refresh")
                .expectBody().isEmpty();

        // then
        UserCredential registeredUser = userCredentialRepository.findById(userId).orElseThrow();
        assertThat(registeredUser.getEmail()).isEqualTo(TEST_EMAIL);
        assertThat(registeredUser.getFirstName()).isEqualTo("John");
        assertThat(registeredUser.getLastName()).isEqualTo("Doe");
        assertThat(registeredUser.getActive()).isTrue();

        keycloak.verify(postRequestedFor(urlPathEqualTo(TOKEN_PATH))
                .withRequestBody(containing("grant_type=authorization_code"))
                .withRequestBody(containing("code=test-auth-code")));
    }

    @Test
    @DisplayName("Keycloak callback в режиме серверной сессии: ставит cookie session_id и сохраняет токены")
    void keycloakCallback_whenServerSessionMode_shouldSetSessionCookieAndStoreTokens() throws Exception {
        // given
        UUID userId = UUID.randomUUID();
        String accessToken = accessToken(userId);
        String refreshToken = refreshToken();
        stubTokenEndpoint(accessToken, refreshToken);

        // when
        EntityExchangeResult<Void> result = webTestClient.post()
                .uri("/auth/keycloak/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(callbackRequest("session"))
                .exchange()
                .expectStatus().isOk()
                .expectCookie().exists("session_id")
                .expectCookie().httpOnly("session_id", true)
                .expectCookie().secure("session_id", true)
                .expectCookie().path("session_id", "/")
                .expectCookie().maxAge("session_id", Duration.ofHours(24))
                .expectCookie().valueEquals("accessToken", "")
                .expectCookie().maxAge("accessToken", Duration.ZERO)
                .expectCookie().valueEquals("refreshToken", "")
                .expectBody().isEmpty();

        // then
        String sessionId = result.getResponseCookies().getFirst("session_id").getValue();
        assertThat(sessionId).isNotBlank();
        assertThat(serverSessionService.getRefreshToken(sessionId)).contains(refreshToken);
        assertThat(userCredentialRepository.findById(userId)).isPresent();
    }

    @Test
    @DisplayName("Keycloak callback: возвращает 401, если Keycloak отклонил обмен кода")
    void keycloakCallback_whenKeycloakReturnsBadRequest_shouldReturnUnauthorized() {
        // given
        keycloak.stubFor(post(urlPathEqualTo(TOKEN_PATH))
                .willReturn(aResponse()
                        .withStatus(400)
                        .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .withBody("{\"error\":\"invalid_grant\"}")));

        // when
        webTestClient.post()
                .uri("/auth/keycloak/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(callbackRequest("cookie"))
                .exchange()
                .expectStatus().isUnauthorized();

        // then
        assertThat(userCredentialRepository.count()).isZero();
    }

    @Test
    @DisplayName("Обновление Keycloak-токена по cookie refreshToken: возвращает новые cookie с токенами")
    void refreshToken_whenRefreshTokenCookieProvided_shouldReturnNewTokenCookies() throws Exception {
        // given
        UUID userId = UUID.randomUUID();
        String refreshToken = refreshToken();
        String newAccessToken = accessToken(userId);
        String newRefreshToken = refreshToken();
        stubTokenEndpoint(newAccessToken, newRefreshToken);

        // when
        webTestClient.post()
                .uri("/auth/token/refresh")
                .cookie("refreshToken", refreshToken)
                .exchange()
                .expectStatus().isNoContent()
                .expectCookie().valueEquals("accessToken", newAccessToken)
                .expectCookie().valueEquals("refreshToken", newRefreshToken)
                .expectBody().isEmpty();

        // then
        keycloak.verify(postRequestedFor(urlPathEqualTo(TOKEN_PATH))
                .withRequestBody(containing("grant_type=refresh_token"))
                .withRequestBody(containing("refresh_token=" + refreshToken)));
    }

    @Test
    @DisplayName("Обновление Keycloak-токена по cookie session_id: обновляет токены серверной сессии")
    void refreshToken_whenSessionCookieProvided_shouldRefreshTokensInServerSession() throws Exception {
        // given
        UUID userId = UUID.randomUUID();
        String sessionId = UUID.randomUUID().toString();
        String oldRefreshToken = refreshToken();
        serverSessionService.saveSession(sessionId, accessToken(userId), oldRefreshToken);

        String newAccessToken = accessToken(userId);
        String newRefreshToken = refreshToken();
        stubTokenEndpoint(newAccessToken, newRefreshToken);

        // when
        webTestClient.post()
                .uri("/auth/token/refresh")
                .cookie("session_id", sessionId)
                .exchange()
                .expectStatus().isOk()
                .expectBody().isEmpty();

        // then
        assertThat(serverSessionService.getRefreshToken(sessionId)).contains(newRefreshToken);
        keycloak.verify(postRequestedFor(urlPathEqualTo(TOKEN_PATH))
                .withRequestBody(containing("grant_type=refresh_token"))
                .withRequestBody(containing("refresh_token=" + oldRefreshToken)));
    }

    private Map<String, String> callbackRequest(String mode) {
        return Map.of(
                "code", "test-auth-code",
                "codeVerifier", "test-code-verifier",
                "redirectUri", "http://localhost:3000/auth/callback",
                "mode", mode);
    }

    private void stubTokenEndpoint(String accessToken, String refreshToken) throws Exception {
        keycloak.stubFor(post(urlPathEqualTo(TOKEN_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .withBody(objectMapper.writeValueAsString(Map.of(
                                "access_token", accessToken,
                                "refresh_token", refreshToken)))));
    }

    private static void stubJwks() {
        keycloak.stubFor(get(urlPathEqualTo(CERTS_PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                        .withBody(jwks())));
    }

    private static String jwks() {
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        String modulus = base64UrlUnsigned(publicKey.getModulus());
        String exponent = base64UrlUnsigned(publicKey.getPublicExponent());
        return "{\"keys\":[{\"kty\":\"RSA\",\"use\":\"sig\",\"alg\":\"RS256\",\"kid\":\""
                + KEY_ID + "\",\"n\":\"" + modulus + "\",\"e\":\"" + exponent + "\"}]}";
    }

    private static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String accessToken(UUID userId) {
        return Jwts.builder()
                .header().keyId(KEY_ID).and()
                .issuer(issuer)
                .subject(userId.toString())
                .claim("email", TEST_EMAIL)
                .claim("given_name", "John")
                .claim("family_name", "Doe")
                .claim("birthDate", "1990-01-01")
                .issuedAt(new Date())
                .expiration(futureDate())
                .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private String refreshToken() {
        return Jwts.builder()
                .header().keyId(KEY_ID).and()
                .issuer(issuer)
                .subject(UUID.randomUUID().toString())
                .issuedAt(new Date())
                .expiration(futureDate())
                .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private Date futureDate() {
        return new Date(System.currentTimeMillis() + 3_600_000L);
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate RSA key pair", e);
        }
    }
}
