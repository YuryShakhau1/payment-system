package by.shakhau.ps.gateway.controller;

import by.shakhau.ps.core.service.model.TokenPayload;
import by.shakhau.ps.gateway.service.JwtService;
import by.shakhau.ps.gateway.service.ReactiveSessionService;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpCookie;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.UUID;

@AllArgsConstructor
@Component
public class JwtAuthenticationFilter implements WebFilter {

    private static final String ACCESS_TOKEN_COOKIE = "accessToken";

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String SESSION_ID_HEADER = "X-Session-Id";
    private static final String ROLES_HEADER = "X-Roles";

    private final JwtService jwtService;
    private final ReactiveSessionService reactiveSessionService;

    @AllArgsConstructor
    @Getter
    public static class UserPrincipal implements UserDetails {
        private final UUID id;
        private final UUID sessionId;
        private final Collection<? extends GrantedAuthority> authorities;

        @Override
        public Collection<? extends GrantedAuthority> getAuthorities() {
            return authorities;
        }

        @Override
        public String getPassword() {
            return "";
        }

        @Override
        public String getUsername() {
            return String.valueOf(id);
        }
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return resolveAccessToken(exchange.getRequest())
                .defaultIfEmpty("")
                .flatMap(token -> authenticateAndProceed(exchange, chain, token));
    }

    private Mono<String> resolveAccessToken(ServerHttpRequest request) {
        HttpCookie sessionCookie = request.getCookies().getFirst("session_id");
        if (sessionCookie != null && StringUtils.hasText(sessionCookie.getValue())) {
            return reactiveSessionService.getAccessToken(sessionCookie.getValue());
        }

        return Mono.justOrEmpty(extractAccessTokenFromCookie(request));
    }

    private Mono<Void> authenticateAndProceed(ServerWebExchange exchange, WebFilterChain chain, String token) {
        TokenPayload payload = StringUtils.hasText(token) ? jwtService.validateAndParse(token) : null;

        if (payload == null || payload.roles() == null || payload.roles().isEmpty()) {
            return chain.filter(withHeaders(exchange, null, null, null));
        }

        var authorities = payload.roles().stream()
                .map(SimpleGrantedAuthority::new)
                .toList();

        var principal = new UserPrincipal(payload.userId(), payload.sessionId(), authorities);
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        var securityContext = new SecurityContextImpl(authentication);

        ServerWebExchange mutatedExchange = withHeaders(
                exchange,
                payload.userId().toString(),
                payload.sessionId().toString(),
                String.join(",", payload.roles()));

        return chain.filter(mutatedExchange)
                .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(Mono.just(securityContext)));
    }

    private ServerWebExchange withHeaders(ServerWebExchange exchange, String userId, String sessionId, String roles) {
        ServerHttpRequest request = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(SESSION_ID_HEADER);
                    headers.remove(ROLES_HEADER);

                    if (userId != null) {
                        headers.set(USER_ID_HEADER, userId);
                        headers.set(SESSION_ID_HEADER, sessionId);
                        headers.set(ROLES_HEADER, roles);
                    }
                })
                .build();

        return exchange.mutate().request(request).build();
    }

    private String extractAccessTokenFromCookie(ServerHttpRequest request) {
        HttpCookie accessTokenCookie = request.getCookies().getFirst(ACCESS_TOKEN_COOKIE);
        return accessTokenCookie != null ? accessTokenCookie.getValue() : null;
    }
}
