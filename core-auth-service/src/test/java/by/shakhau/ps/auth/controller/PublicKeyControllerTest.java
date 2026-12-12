package by.shakhau.ps.auth.controller;

import by.shakhau.ps.auth.service.impl.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicKeyControllerTest {

    private static final String PUBLIC_KEY = "-----BEGIN PUBLIC KEY-----\nkey\n-----END PUBLIC KEY-----";

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private PublicKeyController publicKeyController;

    @Test
    @DisplayName("Публичный ключ: возвращает ключ из JwtService как plain text")
    void findPublicKey_shouldReturnPublicKeyAsPlainText() {
        // given
        when(jwtService.getPublicKeyAsString()).thenReturn(PUBLIC_KEY);

        // when
        ResponseEntity<String> response = publicKeyController.findPublicKey();

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo(PUBLIC_KEY);
    }
}
