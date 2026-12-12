package by.shakhau.ps.auth.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    @DisplayName("Безопасность: бин PasswordEncoder использует BCrypt")
    void passwordEncoder_shouldReturnBCryptPasswordEncoder() {
        // when
        PasswordEncoder passwordEncoder = securityConfig.passwordEncoder();

        // then
        assertThat(passwordEncoder).isInstanceOf(BCryptPasswordEncoder.class);
    }

    @Test
    @DisplayName("Безопасность: BCrypt-хеш совпадает с исходным паролем")
    void passwordEncoder_whenPasswordEncoded_shouldMatchOriginalPassword() {
        // given
        PasswordEncoder passwordEncoder = securityConfig.passwordEncoder();

        // when
        String passwordHash = passwordEncoder.encode("Password1!");

        // then
        assertThat(passwordEncoder.matches("Password1!", passwordHash)).isTrue();
    }

    @Test
    @DisplayName("Безопасность: BCrypt-хеш не совпадает с другим паролем")
    void passwordEncoder_whenWrongPassword_shouldNotMatch() {
        // given
        PasswordEncoder passwordEncoder = securityConfig.passwordEncoder();
        String passwordHash = passwordEncoder.encode("Password1!");

        // when
        boolean matches = passwordEncoder.matches("AnotherPassword1!", passwordHash);

        // then
        assertThat(matches).isFalse();
    }
}
