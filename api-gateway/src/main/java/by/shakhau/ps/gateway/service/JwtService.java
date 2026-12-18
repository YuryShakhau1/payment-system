package by.shakhau.ps.gateway.service;

import by.shakhau.ps.core.component.JwtParser;
import by.shakhau.ps.core.service.model.TokenPayload;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class JwtService {

    private final JwtDecoder keycloakJwtDecoder;
    private final JwtParser jwtParser;
    private final PublicKey publicKey;

    public JwtService(
            JwtDecoder keycloakJwtDecoder,
            JwtParser jwtParser,
            SecurityProps securityProps) {
        this.keycloakJwtDecoder = keycloakJwtDecoder;
        this.jwtParser = jwtParser;
        this.publicKey = parsePublicKey(securityProps.getPublicKeyContent());
    }

    public Claims getClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(publicKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            return null;
        }
    }

    public TokenPayload validateAndParse(String token) {
        if (jwtParser.isKeycloakToken(token)) {
            return parseKeycloakToken(token);
        }
        return parseLocalToken(token);
    }

    private TokenPayload parseKeycloakToken(String token) {
        try {
            Jwt jwt = keycloakJwtDecoder.decode(token);
            UUID userId = UUID.fromString(jwt.getSubject());

            String sid = jwt.getClaimAsString("sid");
            UUID sessionId = StringUtils.hasText(sid)
                    ? UUID.nameUUIDFromBytes(sid.getBytes(StandardCharsets.UTF_8))
                    : UUID.randomUUID();

            List<String> roles = extractKeycloakRoles(jwt);
            return new TokenPayload(userId, sessionId, roles);
        } catch (Exception e) {
            return null;
        }
    }

    private TokenPayload parseLocalToken(String token) {
        try {
            Claims claims = getClaims(token);

            if (claims == null || claims.getExpiration().before(new Date())) {
                return null;
            }

            UUID userId = UUID.fromString(claims.getSubject());
            UUID sessionId = UUID.fromString((String) claims.get("session_id"));
            List<String> roles = claims.get("roles", List.class);

            return new TokenPayload(userId, sessionId, roles != null ? roles : List.of());
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> extractKeycloakRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> rawRoles)) {
            return List.of();
        }
        return rawRoles.stream()
                .map(Object::toString)
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .toList();
    }

    private PublicKey parsePublicKey(String rsaPublicKey) {
        try {
            String cleanKey = rsaPublicKey
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s+", "");
            byte[] publicKeyBytes = Base64.getDecoder().decode(cleanKey);
            var keySpec = new X509EncodedKeySpec(publicKeyBytes);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return kf.generatePublic(keySpec);
        } catch (Exception e) {
            throw new IllegalStateException("Could not parse public RSA key", e);
        }
    }
}
