package by.shakhau.ps.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "spring.security.key-cloak")
@Getter
@Setter
public class KeyCloakProps {

    private String internalDomain;
    private String publicDomain;
    private String clientId;
}
