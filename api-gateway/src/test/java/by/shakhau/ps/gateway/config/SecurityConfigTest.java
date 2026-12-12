package by.shakhau.ps.gateway.config;

import by.shakhau.ps.gateway.controller.JwtAuthenticationFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class SecurityConfigTest {

    @Mock
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    private SecurityConfig securityConfig;

    @BeforeEach
    void setUp() {
        securityConfig = new SecurityConfig(jwtAuthenticationFilter);
    }

    @Test
    @DisplayName("CORS: разрешает передачу credentials")
    void corsConfigurationSource_shouldAllowCredentials() {
        // given
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        MockServerWebExchange exchange = exchange("/api/orders");

        // when
        CorsConfiguration configuration = source.getCorsConfiguration(exchange);

        // then
        assertThat(configuration).isNotNull();
        assertThat(configuration.getAllowCredentials()).isTrue();
    }

    @Test
    @DisplayName("CORS: разрешает любые origin, методы и заголовки")
    void corsConfigurationSource_shouldAllowAnyOriginMethodAndHeader() {
        // given
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        MockServerWebExchange exchange = exchange("/api/orders");

        // when
        CorsConfiguration configuration = source.getCorsConfiguration(exchange);

        // then
        assertThat(configuration).isNotNull();
        assertThat(configuration.getAllowedOriginPatterns()).containsExactly("*");
        assertThat(configuration.getAllowedMethods()).containsExactly("*");
        assertThat(configuration.getAllowedHeaders()).containsExactly("*");
    }

    @Test
    @DisplayName("CORS: конфигурация применяется к любому пути")
    void corsConfigurationSource_whenAnyPath_shouldReturnConfiguration() {
        // given
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        MockServerWebExchange exchange = exchange("/users/me");

        // when
        CorsConfiguration configuration = source.getCorsConfiguration(exchange);

        // then
        assertThat(configuration).isNotNull();
    }

    private MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
    }
}
