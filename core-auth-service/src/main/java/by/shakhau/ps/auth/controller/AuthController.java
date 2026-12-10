package by.shakhau.ps.auth.controller;

import by.shakhau.ps.auth.config.KeyCloakProps;
import by.shakhau.ps.auth.config.SecurityProps;
import by.shakhau.ps.auth.controller.dto.request.KeycloakCallbackRequest;
import by.shakhau.ps.auth.controller.dto.request.LoginRequest;
import by.shakhau.ps.auth.controller.dto.response.KeycloakTokenResponse;
import by.shakhau.ps.auth.model.RefreshToken;
import by.shakhau.ps.auth.model.UserShortCredential;
import by.shakhau.ps.auth.service.RefreshTokenService;
import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.auth.service.impl.JwtService;
import by.shakhau.ps.auth.service.impl.JwtService.TokenInfo;
import by.shakhau.ps.auth.service.impl.ServerSessionService;
import by.shakhau.ps.auth.util.PasswordUtil;
import by.shakhau.ps.core.component.JwtParser;
import by.shakhau.ps.core.controller.exception.UnauthorizedException;
import by.shakhau.ps.core.controller.filter.SimpleAuthenticationFilter.UserPrincipal;
import by.shakhau.ps.core.service.exception.ResourceForbiddenException;
import by.shakhau.ps.core.service.model.UserInfo;
import io.jsonwebtoken.Claims;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static by.shakhau.ps.auth.model.Role.ROLE_USER;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping("/auth")
@AllArgsConstructor
public class AuthController {

    public static final String SESSION_ID = "session_id";
    public static final String ACCESS_TOKEN_COOKIE = "accessToken";
    public static final String REFRESH_TOKEN_COOKIE = "refreshToken";

    private static final String ACCESS_TOKEN_PATH = "/";
    private static final String REFRESH_TOKEN_PATH = "/auth/token/refresh";

    private final JwtDecoder jwtDecoder;
    private final SecurityProps securityProps;
    private final KeyCloakProps keyCloakProps;
    private final PasswordEncoder passwordEncoder;
    private final JwtParser jwtParser;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final UserCredentialService userCredentialService;
    private final ServerSessionService serverSessionService;

    @PostMapping(value = "/login", consumes = APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> login(@Valid @RequestBody LoginRequest request) {
        request.setEmail(request.getEmail().toLowerCase());
        UserShortCredential userCredential = userCredentialService.findByEmail(request.getEmail());

        var password = new StringBuilder().append(request.getPassword());
        if (userCredential == null || !passwordEncoder.matches(password, userCredential.getPasswordHash())) {
            PasswordUtil.clearPassword(request, password);
            throw new UnauthorizedException("Wrong email or password");
        }

        if (!userCredential.getPasswordActive()) {
            PasswordUtil.clearPassword(request, password);
            throw new ResourceForbiddenException(
                    "Password is not active. Change password first. Use POST /auth/users/change-password");
        }

        UUID userId = userCredential.getUserId();
        PasswordUtil.clearPassword(request, password);

        TokenInfo accessToken = jwtService.generateAccessToken(userId);
        String refreshToken = jwtService.generateRefreshToken(userId, accessToken.getSessionId());

        refreshTokenService.save(userId, refreshToken);
        deleteSessionsExceedingLimit(userId);

        return buildTokenResponse(accessToken.getToken(), refreshToken);
    }

    @PostMapping("/token/refresh")
    public ResponseEntity<Void> refreshToken(
            @CookieValue(name = SESSION_ID, required = false) String serverSessionId,
            @CookieValue(name = REFRESH_TOKEN_COOKIE, required = false) String cookieRefreshToken) {

        String refreshToken = StringUtils.hasText(serverSessionId)
                ? serverSessionService.getRefreshToken(serverSessionId)
                .orElseThrow(() -> new UnauthorizedException("Server session expired or not found"))
                : cookieRefreshToken;

        if (!StringUtils.hasText(refreshToken)) {
            throw new UnauthorizedException("Refresh token is missing");
        }

        if (jwtParser.isKeycloakToken(refreshToken)) {
            return refreshKeycloakToken(refreshToken, serverSessionId);
        }

        if (!jwtService.isTokenValid(refreshToken)) {
            throw new UnauthorizedException("Refresh token is invalid");
        }

        Claims claims = jwtService.getClaims(refreshToken);
        UUID userId = UUID.fromString(claims.getSubject());
        UUID sessionId = UUID.fromString((String) claims.get("session_id"));

        String existingTokenHash = refreshTokenService.findTokenHashByUserIdAndSessionId(userId, sessionId);
        if (existingTokenHash == null) {
            throw new UnauthorizedException("Refresh token not found");
        }

        String refreshTokenHash = DigestUtils.sha256Hex(refreshToken);
        if (!refreshTokenHash.equals(existingTokenHash)) {
            throw new UnauthorizedException("Refresh token is not valid");
        }

        var currentSessionId = sessionId.toString();
        TokenInfo generatedAccessToken = jwtService.generateAccessToken(userId, currentSessionId);
        String generatedRefreshToken = jwtService.generateRefreshToken(userId, currentSessionId);

        refreshTokenService.updateToken(userId, sessionId, generatedRefreshToken);

        return buildTokenResponse(generatedAccessToken.getToken(), generatedRefreshToken);
    }

    @PostMapping(value = "/keycloak/callback", consumes = APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> keycloakCallback(@Valid @RequestBody KeycloakCallbackRequest request) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "authorization_code");
        formData.add("client_id", keyCloakProps.getClientId());
        formData.add("code", request.code());
        formData.add("redirect_uri", request.redirectUri());

        String codeVerifier = request.codeVerifier();
        if (codeVerifier != null && !codeVerifier.isBlank()) {
            formData.add("code_verifier", codeVerifier);
        }

        KeycloakTokenResponse tokens = requestKeycloakTokens(formData);
        registerIfNotExists(tokens.accessToken());

        if (request.isServerSession()) {
            return buildSessionResponse(tokens.accessToken(), tokens.refreshToken());
        }
        return buildTokenResponse(tokens.accessToken(), tokens.refreshToken());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal UserPrincipal principal,
            @CookieValue(name = SESSION_ID, required = false) String serverSessionId) {
        UUID userId = principal.getId();

        if (StringUtils.hasText(serverSessionId)) {
            serverSessionService.deleteSession(userId, serverSessionId);
        }

        refreshTokenService.deleteByUserIdAndSessionId(userId, principal.getSessionId());
        return buildLogoutResponse();
    }

    @PostMapping("/logout/all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal UserPrincipal principal) {
        serverSessionService.deleteAllUserSessions(principal.getId());
        refreshTokenService.deleteByUserId(principal.getId());
        return buildLogoutResponse();
    }

    private ResponseEntity<Void> buildSessionResponse(String accessToken, String refreshToken) {
        String sessionId = serverSessionService.createSession(accessToken, refreshToken);

        ResponseCookie sessionCookie = ResponseCookie.from(SESSION_ID, sessionId)
                .httpOnly(true)
                .secure(true)
                .path("/")
                .maxAge(Duration.ofHours(24))
                .sameSite("Lax")
                .build();

        ResponseCookie clearAccess = ResponseCookie.from(ACCESS_TOKEN_COOKIE, "").maxAge(0).path("/").build();
        ResponseCookie clearRefresh = ResponseCookie.from(REFRESH_TOKEN_COOKIE, "").maxAge(0).path("/").build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie.toString())
                .header(HttpHeaders.SET_COOKIE, clearAccess.toString())
                .header(HttpHeaders.SET_COOKIE, clearRefresh.toString())
                .build();
    }

    private void registerIfNotExists(String accessToken) {
        Jwt jwt = jwtDecoder.decode(accessToken);
        UUID userId = UUID.fromString(jwt.getSubject());

        if (userCredentialService.existsByUserId(userId)) {
            return;
        }

        var userInfo = new UserInfo();
        userInfo.setUserId(userId);
        userInfo.setEmail(jwt.getClaimAsString("email"));
        userInfo.setFirstName(jwt.getClaimAsString("given_name"));
        userInfo.setLastName(jwt.getClaimAsString("family_name"));

        String birthDateStr = jwt.getClaimAsString("birthDate");
        if (birthDateStr != null && !birthDateStr.isBlank()) {
            userInfo.setBirthDate(LocalDate.parse(birthDateStr));
        }

        userInfo.setPassword(new StringBuilder());
        userInfo.setPasswordActive(true);
        userInfo.setActive(true);

        userCredentialService.registerExternalUser(userInfo, ROLE_USER);
    }

    private KeycloakTokenResponse requestKeycloakTokens(MultiValueMap<String, String> formData) {
        try {
            KeycloakTokenResponse tokens = RestClient.create()
                    .post()
                    .uri(keyCloakProps.getInternalDomain() + "/realms/shop-app/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .body(KeycloakTokenResponse.class);

            if (tokens == null || tokens.accessToken() == null || tokens.refreshToken() == null) {
                throw new UnauthorizedException("Failed to retrieve tokens from Keycloak");
            }

            return tokens;
        } catch (RestClientResponseException ex) {
            throw new UnauthorizedException("Keycloak token request failed: " + ex.getStatusCode());
        }
    }

    private ResponseEntity<Void> refreshKeycloakToken(String refreshToken, String serverSessionId) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "refresh_token");
        formData.add("client_id", keyCloakProps.getClientId());
        formData.add("refresh_token", refreshToken);

        try {
            KeycloakTokenResponse tokens = RestClient.create()
                    .post()
                    .uri(keyCloakProps.getInternalDomain() + "/realms/shop-app/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .body(KeycloakTokenResponse.class);

            if (tokens == null || tokens.accessToken() == null || tokens.refreshToken() == null) {
                throw new UnauthorizedException("Failed to refresh Keycloak tokens");
            }

            if (StringUtils.hasText(serverSessionId)) {
                serverSessionService.saveSession(serverSessionId, tokens.accessToken(), tokens.refreshToken());
                return ResponseEntity.ok().build();
            }

            return buildTokenResponse(tokens.accessToken(), tokens.refreshToken());
        } catch (RestClientResponseException ex) {
            throw new UnauthorizedException("Keycloak refresh token is invalid or expired");
        }
    }

    private ResponseEntity<Void> buildTokenResponse(String accessToken, String refreshToken) {
        ResponseCookie accessTokenCookie = createAuthCookie(
                ACCESS_TOKEN_COOKIE,
                accessToken,
                ACCESS_TOKEN_PATH,
                securityProps.getAccessExpiration());

        ResponseCookie refreshTokenCookie = createAuthCookie(
                REFRESH_TOKEN_COOKIE,
                refreshToken,
                REFRESH_TOKEN_PATH,
                securityProps.getRefreshExpiration());

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, accessTokenCookie.toString())
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.toString())
                .build();
    }

    private ResponseEntity<Void> buildLogoutResponse() {
        ResponseCookie deletedAccessTokenCookie = createAuthCookie(
                ACCESS_TOKEN_COOKIE,
                "",
                ACCESS_TOKEN_PATH,
                0L);

        ResponseCookie deletedRefreshTokenCookie = createAuthCookie(
                REFRESH_TOKEN_COOKIE,
                "",
                REFRESH_TOKEN_PATH,
                0L);

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, deletedAccessTokenCookie.toString())
                .header(HttpHeaders.SET_COOKIE, deletedRefreshTokenCookie.toString())
                .build();
    }

    private ResponseCookie createAuthCookie(String name, String value, String path, long maxAgeSeconds) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .domain(securityProps.getAuthDomain())
                .path(path)
                .maxAge(maxAgeSeconds)
                .build();
    }

    private void deleteSessionsExceedingLimit(UUID userId) {
        long sessionCount = refreshTokenService.countByUserId(userId);
        int maxSessionCount = securityProps.getMaxSessionCount();

        if (sessionCount > maxSessionCount) {
            List<RefreshToken> tokens = refreshTokenService.findByUserId(userId);
            if (tokens.size() > maxSessionCount) {
                var currentDate = new Date();
                tokens.sort(Comparator.comparing(RefreshToken::getCreatedAt).reversed());

                int firstExpiredOrExcessIndex = 0;
                while (firstExpiredOrExcessIndex < tokens.size()) {
                    if (firstExpiredOrExcessIndex >= maxSessionCount
                            || tokens.get(firstExpiredOrExcessIndex).getExpiryDate().before(currentDate)) {
                        break;
                    }
                    firstExpiredOrExcessIndex++;
                }

                if (firstExpiredOrExcessIndex < tokens.size()) {
                    refreshTokenService.deleteAll(tokens.subList(firstExpiredOrExcessIndex, tokens.size()));
                }
            }
        }
    }
}
