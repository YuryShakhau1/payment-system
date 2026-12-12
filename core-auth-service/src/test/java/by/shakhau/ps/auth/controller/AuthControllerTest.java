package by.shakhau.ps.auth.controller;

import by.shakhau.ps.auth.config.KeyCloakProps;
import by.shakhau.ps.auth.config.SecurityProps;
import by.shakhau.ps.auth.controller.dto.request.LoginRequest;
import by.shakhau.ps.auth.model.RefreshToken;
import by.shakhau.ps.auth.model.UserShortCredential;
import by.shakhau.ps.auth.service.RefreshTokenService;
import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.auth.service.impl.JwtService;
import by.shakhau.ps.auth.service.impl.JwtService.TokenInfo;
import by.shakhau.ps.auth.service.impl.ServerSessionService;
import by.shakhau.ps.core.component.JwtParser;
import by.shakhau.ps.core.controller.exception.UnauthorizedException;
import by.shakhau.ps.core.controller.filter.SimpleAuthenticationFilter.UserPrincipal;
import by.shakhau.ps.core.service.exception.ResourceForbiddenException;
import io.jsonwebtoken.Claims;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthControllerTest {

    private static final String EMAIL = "user@test.com";
    private static final String PASSWORD_HASH = "password-hash";
    private static final long ACCESS_EXPIRATION = 900L;
    private static final long REFRESH_EXPIRATION = 3600L;
    private static final String AUTH_DOMAIN = "localhost";

    @Mock
    private JwtDecoder jwtDecoder;

    @Mock
    private SecurityProps securityProps;

    @Mock
    private KeyCloakProps keyCloakProps;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtParser jwtParser;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private ServerSessionService serverSessionService;

    @Mock
    private Claims claims;

    @InjectMocks
    private AuthController authController;

    @Test
    @DisplayName("Логин: приводит email к нижнему регистру перед поиском пользователя")
    void login_whenEmailHasUpperCase_shouldNormalizeEmailBeforeLookup() {
        // given
        LoginRequest request = new LoginRequest("USER@TEST.COM", new StringBuilder("password"));
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(null);

        // when
        assertThatThrownBy(() -> authController.login(request))
                .isInstanceOf(UnauthorizedException.class);

        // then
        verify(userCredentialService).findByEmail(EMAIL);
    }

    @Test
    @DisplayName("Логин: при валидных данных сохраняет refresh-токен и возвращает auth cookies")
    void login_whenCredentialsValid_shouldSaveRefreshTokenAndReturnAuthCookies() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        LoginRequest request = new LoginRequest(EMAIL, new StringBuilder("password"));
        UserShortCredential credential = userCredential(userId, true);
        stubSecurityProps();
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(credential);
        when(passwordEncoder.matches(any(StringBuilder.class), eq(PASSWORD_HASH))).thenReturn(true);
        when(jwtService.generateAccessToken(userId)).thenReturn(new TokenInfo("access-token", sessionId.toString()));
        when(jwtService.generateRefreshToken(userId, sessionId.toString())).thenReturn("refresh-token");
        when(refreshTokenService.countByUserId(userId)).thenReturn(0L);
        when(securityProps.getMaxSessionCount()).thenReturn(3);

        // when
        ResponseEntity<Void> response = authController.login(request);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE))
                .hasSize(2)
                .anySatisfy(cookie -> assertThat(cookie).startsWith("accessToken=access-token"))
                .anySatisfy(cookie -> assertThat(cookie).startsWith("refreshToken=refresh-token"));
        assertThat(request.getPassword()).isNull();
        verify(refreshTokenService).save(userId, "refresh-token");
    }

    @Test
    @DisplayName("Логин: выбрасывает UnauthorizedException, если пользователь не найден")
    void login_whenUserNotFound_shouldThrowUnauthorizedException() {
        // given
        LoginRequest request = new LoginRequest(EMAIL, new StringBuilder("password"));
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(null);

        // when
        assertThatThrownBy(() -> authController.login(request))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Wrong email or password");

        // then
        assertThat(request.getPassword()).isNull();
        verifyNoInteractions(passwordEncoder, jwtService, refreshTokenService);
    }

    @Test
    @DisplayName("Логин: выбрасывает UnauthorizedException, если пароль не совпадает")
    void login_whenPasswordMismatch_shouldThrowUnauthorizedException() {
        // given
        UUID userId = UUID.randomUUID();
        LoginRequest request = new LoginRequest(EMAIL, new StringBuilder("wrong"));
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(userCredential(userId, true));
        when(passwordEncoder.matches(any(StringBuilder.class), eq(PASSWORD_HASH))).thenReturn(false);

        // when
        assertThatThrownBy(() -> authController.login(request))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Wrong email or password");

        // then
        assertThat(request.getPassword()).isNull();
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    @DisplayName("Логин: выбрасывает ResourceForbiddenException, если пароль не активирован")
    void login_whenPasswordInactive_shouldThrowResourceForbiddenException() {
        // given
        UUID userId = UUID.randomUUID();
        LoginRequest request = new LoginRequest(EMAIL, new StringBuilder("password"));
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(userCredential(userId, false));
        when(passwordEncoder.matches(any(StringBuilder.class), eq(PASSWORD_HASH))).thenReturn(true);

        // when
        assertThatThrownBy(() -> authController.login(request))
                .isInstanceOf(ResourceForbiddenException.class)
                .hasMessageContaining("Password is not active");

        // then
        assertThat(request.getPassword()).isNull();
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    @DisplayName("Логин: удаляет лишние сессии, если их количество превышает лимит")
    void login_whenSessionCountExceedsLimit_shouldDeleteOldestSessions() {
        // given
        UUID userId = UUID.randomUUID();
        stubSuccessfulLogin(userId);
        when(securityProps.getMaxSessionCount()).thenReturn(3);
        when(refreshTokenService.countByUserId(userId)).thenReturn(5L);
        RefreshToken oldest = refreshToken(userId, new Date(1_000L));
        RefreshToken secondOldest = refreshToken(userId, new Date(2_000L));
        RefreshToken thirdOldest = refreshToken(userId, new Date(3_000L));
        RefreshToken fourthOldest = refreshToken(userId, new Date(4_000L));
        RefreshToken newest = refreshToken(userId, new Date(5_000L));
        when(refreshTokenService.findByUserId(userId))
                .thenReturn(new ArrayList<>(List.of(thirdOldest, newest, oldest, fourthOldest, secondOldest)));
        ArgumentCaptor<Collection<RefreshToken>> tokensCaptor = collectionCaptor();

        // when
        authController.login(new LoginRequest(EMAIL, new StringBuilder("password")));

        // then
        verify(refreshTokenService).deleteAll(tokensCaptor.capture());
        assertThat(tokensCaptor.getValue()).containsExactlyInAnyOrder(oldest, secondOldest);
    }

    @Test
    @DisplayName("Логин: удаляет сессии начиная с первой истёкшей, даже если лимит не достигнут")
    void login_whenTokenWithinLimitIsExpired_shouldDeleteFromFirstExpiredToken() {
        // given
        UUID userId = UUID.randomUUID();
        stubSuccessfulLogin(userId);
        when(securityProps.getMaxSessionCount()).thenReturn(3);
        when(refreshTokenService.countByUserId(userId)).thenReturn(5L);
        Date future = new Date(System.currentTimeMillis() + 60_000L);
        RefreshToken oldest = refreshToken(userId, new Date(1_000L), future);
        RefreshToken secondOldest = refreshToken(userId, new Date(2_000L), future);
        RefreshToken thirdOldest = refreshToken(userId, new Date(3_000L), future);
        RefreshToken expired = refreshToken(userId, new Date(4_000L), new Date(1L));
        RefreshToken newest = refreshToken(userId, new Date(5_000L), future);
        when(refreshTokenService.findByUserId(userId))
                .thenReturn(new ArrayList<>(List.of(thirdOldest, newest, oldest, expired, secondOldest)));
        ArgumentCaptor<Collection<RefreshToken>> tokensCaptor = collectionCaptor();

        // when
        authController.login(new LoginRequest(EMAIL, new StringBuilder("password")));

        // then
        verify(refreshTokenService).deleteAll(tokensCaptor.capture());
        assertThat(tokensCaptor.getValue())
                .containsExactlyInAnyOrder(oldest, secondOldest, expired, thirdOldest);
    }

    @Test
    @DisplayName("Логин: не удаляет сессии, если их количество равно лимиту")
    void login_whenSessionCountEqualsLimit_shouldNotDeleteSessions() {
        // given
        UUID userId = UUID.randomUUID();
        stubSuccessfulLogin(userId);
        when(securityProps.getMaxSessionCount()).thenReturn(3);
        when(refreshTokenService.countByUserId(userId)).thenReturn(3L);

        // when
        authController.login(new LoginRequest(EMAIL, new StringBuilder("password")));

        // then
        verify(refreshTokenService, never()).findByUserId(any());
        verify(refreshTokenService, never()).deleteAll(any());
    }

    @Test
    @DisplayName("Обновление токена: использует refresh-токен из серверной сессии")
    void refreshToken_whenServerSessionExists_shouldUseTokenFromServerSession() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String sessionKey = "server-session-id";
        String refreshToken = "refresh-token";
        stubRefreshFlow(userId, sessionId, refreshToken);
        when(serverSessionService.getRefreshToken(sessionKey)).thenReturn(Optional.of(refreshToken));

        // when
        ResponseEntity<Void> response = authController.refreshToken(sessionKey, null);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(serverSessionService).getRefreshToken(sessionKey);
        verify(refreshTokenService).updateToken(userId, sessionId, "new-refresh-token");
    }

    @Test
    @DisplayName("Обновление токена: выбрасывает UnauthorizedException, если серверная сессия истекла")
    void refreshToken_whenServerSessionExpired_shouldThrowUnauthorizedException() {
        // given
        String sessionKey = "expired-session";
        when(serverSessionService.getRefreshToken(sessionKey)).thenReturn(Optional.empty());

        // when
        assertThatThrownBy(() -> authController.refreshToken(sessionKey, "refresh-token"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Server session expired or not found");

        // then
        verifyNoInteractions(jwtParser, jwtService, refreshTokenService);
    }

    @Test
    @DisplayName("Обновление токена: выбрасывает UnauthorizedException, если токен отсутствует")
    void refreshToken_whenNoToken_shouldThrowUnauthorizedException() {
        // when
        assertThatThrownBy(() -> authController.refreshToken(null, null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Refresh token is missing");

        // then
        verifyNoInteractions(jwtParser, jwtService, refreshTokenService);
    }

    @Test
    @DisplayName("Обновление токена: выбрасывает UnauthorizedException, если локальный токен невалиден")
    void refreshToken_whenLocalTokenInvalid_shouldThrowUnauthorizedException() {
        // given
        String refreshToken = "invalid-token";
        when(jwtParser.isKeycloakToken(refreshToken)).thenReturn(false);
        when(jwtService.isTokenValid(refreshToken)).thenReturn(false);

        // when
        assertThatThrownBy(() -> authController.refreshToken(null, refreshToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Refresh token is invalid");

        // then
        verify(refreshTokenService, never()).findTokenHashByUserIdAndSessionId(any(), any());
    }

    @Test
    @DisplayName("Обновление токена: выбрасывает UnauthorizedException, если хеш токена не найден")
    void refreshToken_whenTokenHashNotFound_shouldThrowUnauthorizedException() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String refreshToken = "refresh-token";
        stubLocalToken(userId, sessionId, refreshToken);
        when(refreshTokenService.findTokenHashByUserIdAndSessionId(userId, sessionId)).thenReturn(null);

        // when
        assertThatThrownBy(() -> authController.refreshToken(null, refreshToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Refresh token not found");

        // then
        verify(refreshTokenService, never()).updateToken(any(), any(), any());
    }

    @Test
    @DisplayName("Обновление токена: выбрасывает UnauthorizedException, если хеш токена не совпадает")
    void refreshToken_whenTokenHashMismatch_shouldThrowUnauthorizedException() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String refreshToken = "refresh-token";
        stubLocalToken(userId, sessionId, refreshToken);
        when(refreshTokenService.findTokenHashByUserIdAndSessionId(userId, sessionId))
                .thenReturn("another-hash");

        // when
        assertThatThrownBy(() -> authController.refreshToken(null, refreshToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Refresh token is not valid");

        // then
        verify(refreshTokenService, never()).updateToken(any(), any(), any());
    }

    @Test
    @DisplayName("Обновление токена: при валидном токене ротирует токены и возвращает cookies")
    void refreshToken_whenTokenValid_shouldRotateTokensAndReturnCookies() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String refreshToken = "refresh-token";
        stubRefreshFlow(userId, sessionId, refreshToken);

        // when
        ResponseEntity<Void> response = authController.refreshToken(null, refreshToken);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE))
                .hasSize(2)
                .anySatisfy(cookie -> assertThat(cookie).startsWith("accessToken=new-access-token"))
                .anySatisfy(cookie -> assertThat(cookie).startsWith("refreshToken=new-refresh-token"));
        verify(jwtService).generateAccessToken(userId, sessionId.toString());
        verify(jwtService).generateRefreshToken(userId, sessionId.toString());
        verify(refreshTokenService).updateToken(userId, sessionId, "new-refresh-token");
    }

    @Test
    @DisplayName("Выход: при наличии серверной сессии удаляет её и refresh-токен")
    void logout_whenServerSessionCookiePresent_shouldDeleteServerSessionAndRefreshToken() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, sessionId);
        when(securityProps.getAuthDomain()).thenReturn(AUTH_DOMAIN);

        // when
        ResponseEntity<Void> response = authController.logout(principal, "server-session-id");

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE)).hasSize(2);
        verify(serverSessionService).deleteSession(userId, "server-session-id");
        verify(refreshTokenService).deleteByUserIdAndSessionId(userId, sessionId);
    }

    @Test
    @DisplayName("Выход: без cookie серверной сессии не удаляет серверную сессию")
    void logout_whenServerSessionCookieAbsent_shouldSkipServerSessionDeletion() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, sessionId);
        when(securityProps.getAuthDomain()).thenReturn(AUTH_DOMAIN);

        // when
        authController.logout(principal, null);

        // then
        verify(serverSessionService, never()).deleteSession(any(), any());
        verify(refreshTokenService).deleteByUserIdAndSessionId(userId, sessionId);
    }

    @Test
    @DisplayName("Выход со всех устройств: удаляет все серверные сессии и refresh-токены")
    void logoutAll_shouldDeleteAllServerSessionsAndRefreshTokens() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, sessionId);
        when(securityProps.getAuthDomain()).thenReturn(AUTH_DOMAIN);

        // when
        ResponseEntity<Void> response = authController.logoutAll(principal);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(serverSessionService).deleteAllUserSessions(userId);
        verify(refreshTokenService).deleteByUserId(userId);
    }

    private void stubSecurityProps() {
        when(securityProps.getAccessExpiration()).thenReturn(ACCESS_EXPIRATION);
        when(securityProps.getRefreshExpiration()).thenReturn(REFRESH_EXPIRATION);
        when(securityProps.getAuthDomain()).thenReturn(AUTH_DOMAIN);
    }

    private void stubSuccessfulLogin(UUID userId) {
        stubSecurityProps();
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(userCredential(userId, true));
        when(passwordEncoder.matches(any(StringBuilder.class), eq(PASSWORD_HASH))).thenReturn(true);
        when(jwtService.generateAccessToken(userId)).thenReturn(new TokenInfo("access-token", UUID.randomUUID().toString()));
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("refresh-token");
    }

    private void stubLocalToken(UUID userId, UUID sessionId, String refreshToken) {
        when(jwtParser.isKeycloakToken(refreshToken)).thenReturn(false);
        when(jwtService.isTokenValid(refreshToken)).thenReturn(true);
        when(jwtService.getClaims(refreshToken)).thenReturn(claims);
        when(claims.getSubject()).thenReturn(userId.toString());
        when(claims.get("session_id")).thenReturn(sessionId.toString());
    }

    private void stubRefreshFlow(UUID userId, UUID sessionId, String refreshToken) {
        stubSecurityProps();
        stubLocalToken(userId, sessionId, refreshToken);
        when(refreshTokenService.findTokenHashByUserIdAndSessionId(userId, sessionId))
                .thenReturn(DigestUtils.sha256Hex(refreshToken));
        when(jwtService.generateAccessToken(userId, sessionId.toString()))
                .thenReturn(new TokenInfo("new-access-token", sessionId.toString()));
        when(jwtService.generateRefreshToken(userId, sessionId.toString())).thenReturn("new-refresh-token");
    }

    private UserShortCredential userCredential(UUID userId, boolean passwordActive) {
        UserShortCredential credential = new UserShortCredential();
        credential.setUserId(userId);
        credential.setPasswordHash(PASSWORD_HASH);
        credential.setPasswordActive(passwordActive);
        return credential;
    }

    private RefreshToken refreshToken(UUID userId, Date createdAt) {
        return refreshToken(userId, createdAt, new Date(System.currentTimeMillis() + 60_000L));
    }

    private RefreshToken refreshToken(UUID userId, Date createdAt, Date expiryDate) {
        RefreshToken token = new RefreshToken();
        token.setUserId(userId);
        token.setSessionId(UUID.randomUUID());
        token.setCreatedAt(createdAt);
        token.setExpiryDate(expiryDate);
        return token;
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<Collection<RefreshToken>> collectionCaptor() {
        return ArgumentCaptor.forClass(Collection.class);
    }
}
