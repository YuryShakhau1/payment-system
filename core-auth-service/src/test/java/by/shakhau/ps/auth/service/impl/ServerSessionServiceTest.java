package by.shakhau.ps.auth.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServerSessionServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private SetOperations<String, String> setOperations;

    @InjectMocks
    private ServerSessionService serverSessionService;

    private UUID userId;
    private String accessToken;
    private String refreshToken;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        long exp = Instant.now().plusSeconds(3600).getEpochSecond();
        String payloadJson = "{\"sub\":\"%s\",\"exp\":%d}".formatted(userId, exp);
        String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadJson.getBytes());

        accessToken = "header." + encodedPayload + ".signature";
        refreshToken = "header." + encodedPayload + ".signature";
    }

    @Test
    void shouldCreateSessionSuccessfully() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        String sessionId = serverSessionService.createSession(accessToken, refreshToken);

        assertTrue(sessionId != null && !sessionId.isBlank());
        verify(valueOperations).set(anyString(), anyString(), any(Duration.class));
        verify(setOperations).add(anyString(), eq(sessionId));
    }

    @Test
    void shouldReturnRefreshTokenWhenSessionExists() throws Exception {
        String sessionId = UUID.randomUUID().toString();
        String json = "{\"refreshToken\":\"refresh_token_val\"}";

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn(json);

        Optional<String> result = serverSessionService.getRefreshToken(sessionId);

        assertTrue(result.isPresent());
        assertEquals("refresh_token_val", result.get());
    }

    @Test
    void shouldReturnEmptyWhenSessionDoesNotExist() {
        String sessionId = UUID.randomUUID().toString();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn(null);

        Optional<String> result = serverSessionService.getRefreshToken(sessionId);

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldDeleteSessionSuccessfully() {
        String sessionId = UUID.randomUUID().toString();
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        serverSessionService.deleteSession(userId, sessionId);

        verify(redisTemplate).delete("auth:session:" + sessionId);
        verify(setOperations).remove("auth:user-sessions:" + userId, sessionId);
    }

    @Test
    void shouldDeleteAllUserSessionsSuccessfully() {
        String sessionId = UUID.randomUUID().toString();
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("auth:user-sessions:" + userId)).thenReturn(Set.of(sessionId));

        serverSessionService.deleteAllUserSessions(userId);

        verify(redisTemplate).delete(java.util.List.of("auth:session:" + sessionId));
        verify(redisTemplate).delete("auth:user-sessions:" + userId);
    }

    @Test
    @DisplayName("Сохранение сессии: сохраняет токены с TTL из refresh-токена")
    void saveSession_whenCalled_shouldStoreTokensWithTtlFromRefreshToken() {
        // given
        String sessionId = UUID.randomUUID().toString();
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);

        // when
        serverSessionService.saveSession(sessionId, accessToken, refreshToken);

        // then
        verify(valueOperations).set(eq("auth:session:" + sessionId), anyString(), ttlCaptor.capture());
        assertThat(ttlCaptor.getValue()).isBetween(Duration.ofMinutes(58), Duration.ofHours(1));
    }

    @Test
    @DisplayName("Создание сессии: без пользователя в access-токене не регистрирует сессию пользователя")
    void createSession_whenAccessTokenHasNoUserId_shouldNotRegisterUserSession() {
        // given
        String accessTokenWithoutUserId = tokenWithPayload("{\"exp\":1}");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // when
        String sessionId = serverSessionService.createSession(accessTokenWithoutUserId, refreshToken);

        // then
        assertThat(sessionId).isNotBlank();
        verify(valueOperations).set(anyString(), anyString(), any(Duration.class));
        verifyNoInteractions(setOperations);
    }

    @Test
    @DisplayName("Удаление сессии: без userId удаляет только ключ сессии")
    void deleteSession_whenUserIdIsNull_shouldDeleteOnlySessionKey() {
        // given
        String sessionId = UUID.randomUUID().toString();

        // when
        serverSessionService.deleteSession(null, sessionId);

        // then
        verify(redisTemplate).delete("auth:session:" + sessionId);
        verifyNoInteractions(setOperations);
    }

    @Test
    @DisplayName("Получение refresh-токена: возвращает пустое значение при повреждённом JSON")
    void getRefreshToken_whenJsonIsMalformed_shouldReturnEmpty() {
        // given
        String sessionId = UUID.randomUUID().toString();
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:session:" + sessionId)).thenReturn("not-a-json");

        // when
        Optional<String> result = serverSessionService.getRefreshToken(sessionId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Создание сессии: использует fallback-TTL, если в refresh-токене нет exp")
    void createSession_whenRefreshTokenHasNoExpiration_shouldUseFallbackTtl() {
        // given
        String refreshTokenWithoutExp = tokenWithPayload("{\"sub\":\"%s\"}".formatted(userId));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);

        // when
        serverSessionService.createSession(accessToken, refreshTokenWithoutExp);

        // then
        verify(valueOperations).set(anyString(), anyString(), ttlCaptor.capture());
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofHours(24));
    }

    @Test
    @DisplayName("Создание сессии: использует TTL в одну секунду для истёкшего refresh-токена")
    void createSession_whenRefreshTokenExpired_shouldUseOneSecondTtl() {
        // given
        String expiredRefreshToken = tokenWithPayload(
                "{\"sub\":\"%s\",\"exp\":%d}".formatted(userId, Instant.now().minusSeconds(100).getEpochSecond()));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);

        // when
        serverSessionService.createSession(accessToken, expiredRefreshToken);

        // then
        verify(valueOperations).set(anyString(), anyString(), ttlCaptor.capture());
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("Создание сессии: использует fallback-TTL для невалидного refresh-токена")
    void createSession_whenRefreshTokenMalformed_shouldUseFallbackTtl() {
        // given
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);

        // when
        serverSessionService.createSession(accessToken, "invalid-token");

        // then
        verify(valueOperations).set(anyString(), anyString(), ttlCaptor.capture());
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofHours(24));
    }

    @Test
    @DisplayName("Удаление всех сессий: при отсутствии сессий удаляет только ключ пользователя")
    void deleteAllUserSessions_whenNoSessions_shouldDeleteOnlyUserKey() {
        // given
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("auth:user-sessions:" + userId)).thenReturn(Set.of());

        // when
        serverSessionService.deleteAllUserSessions(userId);

        // then
        verify(redisTemplate).delete("auth:user-sessions:" + userId);
        verify(redisTemplate, never()).delete(anyList());
    }

    private String tokenWithPayload(String payloadJson) {
        String encodedPayload = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(payloadJson.getBytes());
        return "header." + encodedPayload + ".signature";
    }
}
