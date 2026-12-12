package by.shakhau.ps.gateway.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityPropsTest {

    @Mock
    private Resource publicKey;

    private SecurityProps securityProps;

    @BeforeEach
    void setUp() {
        securityProps = new SecurityProps();
        securityProps.setPublicKey(publicKey);
    }

    @Test
    @DisplayName("Настройки JWT: возвращает содержимое ресурса публичного ключа")
    void getPublicKeyContent_whenResourceReadable_shouldReturnContent() throws IOException {
        // given
        String publicKeyContent = "-----BEGIN PUBLIC KEY-----\nkey\n-----END PUBLIC KEY-----";
        when(publicKey.getContentAsString(StandardCharsets.UTF_8)).thenReturn(publicKeyContent);

        // when
        String result = securityProps.getPublicKeyContent();

        // then
        assertThat(result).isEqualTo(publicKeyContent);
    }

    @Test
    @DisplayName("Настройки JWT: выбрасывает IllegalStateException при ошибке чтения ключа")
    void getPublicKeyContent_whenReadFails_shouldThrowIllegalStateException() throws IOException {
        // given
        when(publicKey.getContentAsString(StandardCharsets.UTF_8))
                .thenThrow(new IOException("read failed"));

        // when
        assertThatThrownBy(() -> securityProps.getPublicKeyContent())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Could not read public key")
                .hasCauseInstanceOf(IOException.class);

        // then
        assertThat(securityProps.getPublicKey()).isSameAs(publicKey);
    }
}
