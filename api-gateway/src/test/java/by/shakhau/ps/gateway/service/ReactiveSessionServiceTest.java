package by.shakhau.ps.gateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReactiveSessionServiceTest {

    @Mock
    private ReactiveStringRedisTemplate redisTemplate;

    @Mock
    private ReactiveValueOperations<String, String> valueOperations;

    private ReactiveSessionService reactiveSessionService;

    @BeforeEach
    void setUp() {
        reactiveSessionService = new ReactiveSessionService(redisTemplate, new ObjectMapper());
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    @DisplayName("Сессия: возвращает access-токен из Redis по ключу сессии")
    void getAccessToken_whenSessionExists_shouldReturnAccessToken() {
        // given
        String sessionId = "session-1";
        String json = "{\"accessToken\":\"access-token\",\"refreshToken\":\"refresh-token\"}";
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn(Mono.just(json));

        // when
        Mono<String> accessToken = reactiveSessionService.getAccessToken(sessionId);

        // then
        StepVerifier.create(accessToken)
                .expectNext("access-token")
                .verifyComplete();
    }

    @Test
    @DisplayName("Сессия: возвращает пустой Mono, если ключа в Redis нет")
    void getAccessToken_whenSessionMissing_shouldReturnEmpty() {
        // given
        String sessionId = "unknown-session";
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn(Mono.empty());

        // when
        Mono<String> accessToken = reactiveSessionService.getAccessToken(sessionId);

        // then
        StepVerifier.create(accessToken).verifyComplete();
    }

    @Test
    @DisplayName("Сессия: возвращает пустой Mono при повреждённом JSON")
    void getAccessToken_whenJsonMalformed_shouldReturnEmpty() {
        // given
        String sessionId = "session-1";
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn(Mono.just("not-a-json"));

        // when
        Mono<String> accessToken = reactiveSessionService.getAccessToken(sessionId);

        // then
        StepVerifier.create(accessToken).verifyComplete();
    }

    @Test
    @DisplayName("Сессия: возвращает пустой Mono, если в JSON нет accessToken")
    void getAccessToken_whenAccessTokenMissing_shouldReturnEmpty() {
        // given
        String sessionId = "session-1";
        String json = "{\"refreshToken\":\"refresh-token\"}";
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn(Mono.just(json));

        // when
        Mono<String> accessToken = reactiveSessionService.getAccessToken(sessionId);

        // then
        StepVerifier.create(accessToken).verifyComplete();
    }
}
