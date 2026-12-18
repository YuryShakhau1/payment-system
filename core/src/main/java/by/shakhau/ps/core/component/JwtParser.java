package by.shakhau.ps.core.component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Base64;

@AllArgsConstructor
@Component
public class JwtParser {

    private final ObjectMapper objectMapper;

    public boolean isKeycloakToken(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) {
                return false;
            }

            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode headerNode = objectMapper.readTree(headerBytes);
            return headerNode.hasNonNull("kid");
        } catch (Exception e) {
            return false;
        }
    }
}
