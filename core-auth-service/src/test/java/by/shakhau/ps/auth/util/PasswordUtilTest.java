package by.shakhau.ps.auth.util;

import by.shakhau.ps.core.model.Password;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordUtilTest {

    @Test
    void shouldReturnTrueWhenPasswordsAreEqual() {
        StringBuilder p1 = new StringBuilder("secret123");
        StringBuilder p2 = new StringBuilder("secret123");

        assertTrue(PasswordUtil.equals(p1, p2));
    }

    @Test
    void shouldReturnFalseWhenPasswordsAreDifferent() {
        StringBuilder p1 = new StringBuilder("secret123");
        StringBuilder p2 = new StringBuilder("different");

        assertFalse(PasswordUtil.equals(p1, p2));
    }

    @Test
    void shouldClearPasswordStringBuilder() {
        StringBuilder p = new StringBuilder("secret123");
        PasswordUtil.clearPassword(p);
        assertTrue(p.isEmpty());
    }

    @Test
    void shouldClearPasswordObject() {
        DummyPassword dummy = new DummyPassword(new StringBuilder("secret123"));
        PasswordUtil.clearPassword(dummy);
        assertTrue(dummy.getPassword() == null);
    }

    @Test
    void clearPassword_whenBuilderIsEmpty_shouldKeepItEmpty() {
        StringBuilder emptyPassword = new StringBuilder();

        PasswordUtil.clearPassword(emptyPassword);

        assertThat(emptyPassword).isEmpty();
    }

    private static class DummyPassword implements Password {
        private StringBuilder password;

        public DummyPassword(StringBuilder password) {
            this.password = password;
        }

        @Override
        public StringBuilder getPassword() {
            return password;
        }

        @Override
        public void setPassword(StringBuilder password) {
            this.password = password;
        }
    }
}
