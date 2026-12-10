package by.shakhau.ps.auth.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ServerSessionService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String PREFIX = "auth:session:";
    private static final String USER_SESSIONS_PREFIX = "auth:user-sessions:";
    private static final Duration FALLBACK_TTL = Duration.ofHours(24);

    public String createSession(String accessToken, String refreshToken) {
        String sessionId = UUID.randomUUID().toString();
        Duration ttl = extractTtlFromJwt(refreshToken);

        saveSession(sessionId, accessToken, refreshToken, ttl);

        UUID userId = extractUserIdFromJwt(accessToken);
        if (userId != null) {
            String userKey = USER_SESSIONS_PREFIX + userId;
            redisTemplate.opsForSet().add(userKey, sessionId);
            redisTemplate.expire(userKey, ttl);
        }

        return sessionId;
    }

    public void saveSession(String sessionId, String accessToken, String refreshToken) {
        saveSession(sessionId, accessToken, refreshToken, extractTtlFromJwt(refreshToken));
    }

    private void saveSession(String sessionId, String accessToken, String refreshToken, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "accessToken", accessToken,
                    "refreshToken", refreshToken
            ));
            redisTemplate.opsForValue().set(PREFIX + sessionId, json, ttl);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize session tokens", e);
        }
    }

    public Optional<String> getRefreshToken(String sessionId) {
        String json = redisTemplate.opsForValue().get(PREFIX + sessionId);
        if (json == null) return Optional.empty();
        try {
            return Optional.ofNullable(objectMapper.readTree(json).path("refreshToken").asText(null));
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
    }

    public void deleteSession(UUID userId, String sessionId) {
        redisTemplate.delete(PREFIX + sessionId);
        if (userId != null) {
            redisTemplate.opsForSet().remove(USER_SESSIONS_PREFIX + userId, sessionId);
        }
    }

    public void deleteAllUserSessions(UUID userId) {
        String userKey = USER_SESSIONS_PREFIX + userId;
        Set<String> sessionIds = redisTemplate.opsForSet().members(userKey);
        if (sessionIds != null && !sessionIds.isEmpty()) {
            List<String> keysToDelete = sessionIds.stream().map(id -> PREFIX + id).toList();
            redisTemplate.delete(keysToDelete);
        }
        redisTemplate.delete(userKey);
    }

    private Duration extractTtlFromJwt(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) {
                return FALLBACK_TTL;
            }

            byte[] decodedPayload = Base64.getUrlDecoder().decode(parts[1]);
            long expSeconds = objectMapper.readTree(decodedPayload).path("exp").asLong(0);
            if (expSeconds == 0) {
                return FALLBACK_TTL;
            }

            Duration remaining = Duration.between(Instant.now(), Instant.ofEpochSecond(expSeconds));
            return remaining.isNegative() || remaining.isZero() ? Duration.ofSeconds(1) : remaining;
        } catch (Exception e) {
            return FALLBACK_TTL;
        }
    }

    private UUID extractUserIdFromJwt(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) {
                return null;
            }

            byte[] decodedPayload = Base64.getUrlDecoder().decode(parts[1]);
            String sub = objectMapper.readTree(decodedPayload).path("sub").asText(null);
            return sub != null ? UUID.fromString(sub) : null;
        } catch (Exception e) {
            return null;
        }
    }
}
