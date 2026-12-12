package by.shakhau.ps.auth.controller;

import by.shakhau.ps.auth.config.SecurityProps;
import by.shakhau.ps.auth.controller.dto.request.ChangePasswordRequest;
import by.shakhau.ps.auth.controller.dto.response.UserResponse;
import by.shakhau.ps.auth.mapper.UserCredentialMapper;
import by.shakhau.ps.auth.model.UserCredential;
import by.shakhau.ps.auth.model.UserShortCredential;
import by.shakhau.ps.auth.service.UserCredentialService;
import by.shakhau.ps.auth.service.UserRoleService;
import by.shakhau.ps.core.controller.exception.CustomValidationException;
import by.shakhau.ps.core.controller.filter.SimpleAuthenticationFilter.UserPrincipal;
import by.shakhau.ps.core.service.exception.ResourceForbiddenException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserCredentialControllerTest {

    private static final String EMAIL = "user@test.com";
    private static final String PASSWORD_HASH = "password-hash";

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserCredentialMapper mapper;

    @Mock
    private UserRoleService userRoleService;

    @Mock
    private UserCredentialService userCredentialService;

    @Mock
    private SecurityProps securityProps;

    @InjectMocks
    private UserCredentialController userCredentialController;

    @Test
    @DisplayName("Текущий пользователь: возвращает данные, смаппленные из учётной записи")
    void findCurrentUser_shouldReturnMappedUserResponse() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, sessionId);
        UserCredential credential = new UserCredential();
        UserResponse userResponse = new UserResponse(userId, "John", "Doe", EMAIL, true);
        when(userCredentialService.findByUserId(userId)).thenReturn(credential);
        when(mapper.toGetUserResponse(credential)).thenReturn(userResponse);

        // when
        ResponseEntity<UserResponse> response = userCredentialController.findCurrentUser(principal);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isSameAs(userResponse);
        verify(userCredentialService).findByUserId(userId);
        verify(mapper).toGetUserResponse(credential);
    }

    @Test
    @DisplayName("Смена пароля: выбрасывает ошибку, если новый пароль и его повтор не совпадают")
    void changePassword_whenNewPasswordsDoNotMatch_shouldThrowCustomValidationException() {
        // given
        ChangePasswordRequest request = changePasswordRequest("OldPass1!", "NewPass1!", "Another1!");

        // when
        assertThatThrownBy(() -> userCredentialController.changePassword(request))
                .isInstanceOf(CustomValidationException.class)
                .hasMessage("New password and repeat password must match");

        // then
        verifyNoInteractions(passwordEncoder, userCredentialService);
    }

    @Test
    @DisplayName("Смена пароля: выбрасывает ошибку, если новый пароль совпадает с текущим")
    void changePassword_whenNewPasswordEqualsCurrent_shouldThrowCustomValidationException() {
        // given
        ChangePasswordRequest request = changePasswordRequest("SamePass1!", "SamePass1!", "SamePass1!");

        // when
        assertThatThrownBy(() -> userCredentialController.changePassword(request))
                .isInstanceOf(CustomValidationException.class)
                .hasMessage("Password and new password must be different");

        // then
        verifyNoInteractions(passwordEncoder, userCredentialService);
    }

    @Test
    @DisplayName("Смена пароля: выбрасывает ошибку, если пользователь с таким email не найден")
    void changePassword_whenUserNotFound_shouldThrowResourceForbiddenException() {
        // given
        ChangePasswordRequest request = changePasswordRequest("OldPass1!", "NewPass1!", "NewPass1!");
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(null);

        // when
        assertThatThrownBy(() -> userCredentialController.changePassword(request))
                .isInstanceOf(ResourceForbiddenException.class)
                .hasMessage("Wrong email or password");

        // then
        assertThat(request.getPassword()).isNull();
        verifyNoInteractions(passwordEncoder);
        verify(userCredentialService, never()).updatePassword(any(), any());
    }

    @Test
    @DisplayName("Смена пароля: выбрасывает ошибку, если текущий пароль не совпадает")
    void changePassword_whenCurrentPasswordMismatch_shouldThrowResourceForbiddenException() {
        // given
        UUID userId = UUID.randomUUID();
        ChangePasswordRequest request = changePasswordRequest("OldPass1!", "NewPass1!", "NewPass1!");
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(userCredential(userId));
        when(passwordEncoder.matches(any(StringBuilder.class), eq(PASSWORD_HASH))).thenReturn(false);

        // when
        assertThatThrownBy(() -> userCredentialController.changePassword(request))
                .isInstanceOf(ResourceForbiddenException.class)
                .hasMessage("Wrong email or password");

        // then
        assertThat(request.getPassword()).isNull();
        assertThat(request.getRepeatNewPassword()).isNull();
        verify(userCredentialService, never()).updatePassword(any(), any());
    }

    @Test
    @DisplayName("Смена пароля: при валидных данных обновляет пароль и очищает секреты в запросе")
    void changePassword_whenDataValid_shouldUpdatePasswordAndClearSecrets() {
        // given
        UUID userId = UUID.randomUUID();
        ChangePasswordRequest request = changePasswordRequest("OldPass1!", "NewPass1!", "NewPass1!");
        StringBuilder newPassword = request.getNewPassword();
        when(userCredentialService.findByEmail(EMAIL)).thenReturn(userCredential(userId));
        when(passwordEncoder.matches(any(StringBuilder.class), eq(PASSWORD_HASH))).thenReturn(true);

        // when
        ResponseEntity<Void> response = userCredentialController.changePassword(request);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(userCredentialService).updatePassword(userId, newPassword);
        assertThat(request.getNewPassword()).isNull();
        assertThat(request.getRepeatNewPassword()).isNull();
    }

    private ChangePasswordRequest changePasswordRequest(
            String password, String newPassword, String repeatNewPassword) {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setEmail(EMAIL);
        request.setPassword(new StringBuilder(password));
        request.setNewPassword(new StringBuilder(newPassword));
        request.setRepeatNewPassword(new StringBuilder(repeatNewPassword));
        return request;
    }

    private UserShortCredential userCredential(UUID userId) {
        UserShortCredential credential = new UserShortCredential();
        credential.setUserId(userId);
        credential.setPasswordHash(PASSWORD_HASH);
        return credential;
    }
}
