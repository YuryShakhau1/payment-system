package by.shakhau.ps.gateway.controller;

import by.shakhau.ps.core.service.model.TokenPayload;
import by.shakhau.ps.gateway.service.JwtService;
import by.shakhau.ps.gateway.service.ReactiveSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpCookie;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JwtAuthenticationFilterTest {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String SESSION_ID_HEADER = "X-Session-Id";
    private static final String ROLES_HEADER = "X-Roles";

    @Mock
    private JwtService jwtService;

    @Mock
    private ReactiveSessionService reactiveSessionService;

    @Mock
    private WebFilterChain chain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(jwtService, reactiveSessionService);
        when(chain.filter(any())).thenReturn(Mono.empty());
    }

    @Test
    @DisplayName("Фильтр JWT: при наличии session_id берёт access-токен из Redis")
    void filter_whenSessionCookiePresent_shouldUseTokenFromReactiveSession() {
        // given
        TokenPayload payload = payload(List.of("ROLE_USER"));
        when(reactiveSessionService.getAccessToken("session-key")).thenReturn(Mono.just("redis-token"));
        when(jwtService.validateAndParse("redis-token")).thenReturn(payload);
        MockServerWebExchange exchange = exchange(new HttpCookie("session_id", "session-key"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        verify(reactiveSessionService).getAccessToken("session-key");
        verify(jwtService).validateAndParse("redis-token");
    }

    @Test
    @DisplayName("Фильтр JWT: при пустом session_id использует cookie accessToken")
    void filter_whenSessionCookieBlank_shouldFallbackToAccessTokenCookie() {
        // given
        TokenPayload payload = payload(List.of("ROLE_USER"));
        when(jwtService.validateAndParse("cookie-token")).thenReturn(payload);
        MockServerWebExchange exchange = exchange(
                new HttpCookie("session_id", "   "),
                new HttpCookie("accessToken", "cookie-token"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        verifyNoInteractions(reactiveSessionService);
        verify(jwtService).validateAndParse("cookie-token");
    }

    @Test
    @DisplayName("Фильтр JWT: session_id имеет приоритет над cookie accessToken")
    void filter_whenSessionCookiePresent_shouldIgnoreAccessTokenCookie() {
        // given
        TokenPayload payload = payload(List.of("ROLE_USER"));
        when(reactiveSessionService.getAccessToken("session-key")).thenReturn(Mono.just("redis-token"));
        when(jwtService.validateAndParse("redis-token")).thenReturn(payload);
        MockServerWebExchange exchange = exchange(
                new HttpCookie("session_id", "session-key"),
                new HttpCookie("accessToken", "cookie-token"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        verify(jwtService, never()).validateAndParse("cookie-token");
    }

    @Test
    @DisplayName("Фильтр JWT: без cookies пропускает запрос без аутентификации")
    void filter_whenNoCookies_shouldProceedWithoutAuthentication() {
        // given
        MockServerWebExchange exchange = exchange();

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        verify(jwtService, never()).validateAndParse(anyString());
        verify(chain).filter(any());
    }

    @Test
    @DisplayName("Фильтр JWT: если сессия в Redis отсутствует, пропускает запрос без аутентификации")
    void filter_whenSessionTokenMissing_shouldProceedWithoutAuthentication() {
        // given
        when(reactiveSessionService.getAccessToken("session-key")).thenReturn(Mono.empty());
        MockServerWebExchange exchange = exchange(new HttpCookie("session_id", "session-key"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        verify(jwtService, never()).validateAndParse(anyString());
        verify(chain).filter(any());
    }

    @Test
    @DisplayName("Фильтр JWT: при невалидном токене пропускает запрос без аутентификации")
    void filter_whenTokenInvalid_shouldProceedWithoutAuthentication() {
        // given
        when(jwtService.validateAndParse("invalid-token")).thenReturn(null);
        MockServerWebExchange exchange = exchange(new HttpCookie("accessToken", "invalid-token"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        ServerWebExchange mutatedExchange = capturedExchange();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(USER_ID_HEADER)).isNull();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(ROLES_HEADER)).isNull();
    }

    @Test
    @DisplayName("Фильтр JWT: при null-ролях пропускает запрос без аутентификации")
    void filter_whenRolesAreNull_shouldProceedWithoutAuthentication() {
        // given
        when(jwtService.validateAndParse("token")).thenReturn(payload(null));
        MockServerWebExchange exchange = exchange(new HttpCookie("accessToken", "token"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        assertThat(capturedExchange().getRequest().getHeaders().getFirst(USER_ID_HEADER)).isNull();
    }

    @Test
    @DisplayName("Фильтр JWT: при пустых ролях пропускает запрос без аутентификации")
    void filter_whenRolesAreEmpty_shouldProceedWithoutAuthentication() {
        // given
        when(jwtService.validateAndParse("token")).thenReturn(payload(List.of()));
        MockServerWebExchange exchange = exchange(new HttpCookie("accessToken", "token"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        assertThat(capturedExchange().getRequest().getHeaders().getFirst(USER_ID_HEADER)).isNull();
    }

    @Test
    @DisplayName("Фильтр JWT: при валидном токене проставляет заголовки пользователя")
    void filter_whenValidToken_shouldSetUserIdSessionIdAndRolesHeaders() {
        // given
        TokenPayload payload = payload(List.of("ROLE_USER", "ROLE_ADMIN"));
        when(jwtService.validateAndParse("token")).thenReturn(payload);
        MockServerWebExchange exchange = exchange(new HttpCookie("accessToken", "token"));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        ServerWebExchange mutatedExchange = capturedExchange();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(USER_ID_HEADER))
                .isEqualTo(payload.userId().toString());
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(SESSION_ID_HEADER))
                .isEqualTo(payload.sessionId().toString());
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(ROLES_HEADER))
                .isEqualTo("ROLE_USER,ROLE_ADMIN");
    }

    @Test
    @DisplayName("Фильтр JWT: перезаписывает подменённые входящие заголовки значениями из токена")
    void filter_whenIncomingSpoofedHeaders_shouldOverrideThemWithTokenValues() {
        // given
        TokenPayload payload = payload(List.of("ROLE_USER"));
        when(jwtService.validateAndParse("token")).thenReturn(payload);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api")
                        .header(USER_ID_HEADER, "spoofed-user")
                        .header(SESSION_ID_HEADER, "spoofed-session")
                        .header(ROLES_HEADER, "ROLE_ADMIN")
                        .cookie(new HttpCookie("accessToken", "token"))
                        .build());

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        ServerWebExchange mutatedExchange = capturedExchange();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(USER_ID_HEADER))
                .isEqualTo(payload.userId().toString());
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(SESSION_ID_HEADER))
                .isEqualTo(payload.sessionId().toString());
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(ROLES_HEADER))
                .isEqualTo("ROLE_USER");
    }

    @Test
    @DisplayName("Фильтр JWT: без валидного токена удаляет подменённые входящие заголовки")
    void filter_whenNoValidToken_shouldRemoveIncomingSpoofedHeaders() {
        // given
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api")
                        .header(USER_ID_HEADER, "spoofed-user")
                        .header(SESSION_ID_HEADER, "spoofed-session")
                        .header(ROLES_HEADER, "ROLE_ADMIN")
                        .build());

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        ServerWebExchange mutatedExchange = capturedExchange();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(USER_ID_HEADER)).isNull();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(SESSION_ID_HEADER)).isNull();
        assertThat(mutatedExchange.getRequest().getHeaders().getFirst(ROLES_HEADER)).isNull();
    }

    @Test
    @DisplayName("Фильтр JWT: при валидном токене сохраняет аутентификацию в реактивном SecurityContext")
    void filter_whenValidToken_shouldStoreAuthenticationInReactiveSecurityContext() {
        // given
        TokenPayload payload = payload(List.of("ROLE_USER"));
        when(jwtService.validateAndParse("token")).thenReturn(payload);
        MockServerWebExchange exchange = exchange(new HttpCookie("accessToken", "token"));
        AtomicReference<SecurityContext> contextReference = new AtomicReference<>();
        when(chain.filter(any())).thenReturn(
                Mono.defer(() -> ReactiveSecurityContextHolder.getContext()
                        .doOnNext(contextReference::set)
                        .then()));

        // when
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // then
        assertThat(contextReference.get()).isNotNull();
        assertThat(contextReference.get().getAuthentication()).isNotNull();
        assertThat(contextReference.get().getAuthentication().getPrincipal())
                .isInstanceOf(JwtAuthenticationFilter.UserPrincipal.class);
        assertThat(contextReference.get().getAuthentication().getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_USER");
    }

    @Test
    @DisplayName("UserPrincipal: возвращает id в username, пустой пароль и переданные authorities")
    void userPrincipal_shouldExposeIdAuthoritiesAndEmptyPassword() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));

        // when
        JwtAuthenticationFilter.UserPrincipal principal =
                new JwtAuthenticationFilter.UserPrincipal(userId, sessionId, authorities);

        // then
        assertThat(principal.getId()).isEqualTo(userId);
        assertThat(principal.getSessionId()).isEqualTo(sessionId);
        assertThat(principal.getUsername()).isEqualTo(userId.toString());
        assertThat(principal.getPassword()).isEmpty();
        assertThat(principal.getAuthorities()).isEqualTo(authorities);
    }

    private MockServerWebExchange exchange(HttpCookie... cookies) {
        return MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/orders").cookie(cookies).build());
    }

    private TokenPayload payload(List<String> roles) {
        return new TokenPayload(UUID.randomUUID(), UUID.randomUUID(), roles);
    }

    private ServerWebExchange capturedExchange() {
        ArgumentCaptor<ServerWebExchange> exchangeCaptor =
                ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(exchangeCaptor.capture());
        return exchangeCaptor.getValue();
    }
}
