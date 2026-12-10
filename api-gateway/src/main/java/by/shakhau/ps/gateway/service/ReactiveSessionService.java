package by.shakhau.ps.gateway.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReactiveSessionService {

    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String KEY_PREFIX = "auth:session:";

    public record StoredTokens(String accessToken, String refreshToken) {}

    public Mono<String> getAccessToken(String sessionId) {
        return redisTemplate.opsForValue()
                .get(KEY_PREFIX + sessionId)
                .flatMap(json -> {
                    try {
                        StoredTokens tokens = objectMapper.readValue(json, StoredTokens.class);
                        return Mono.justOrEmpty(tokens.accessToken());
                    } catch (JsonProcessingException e) {
                        return Mono.empty();
                    }
                });
    }
}
