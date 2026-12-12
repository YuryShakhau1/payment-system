package by.shakhau.ps.auth.controller;

import by.shakhau.ps.auth.controller.dto.request.AddUserRolesRequest;
import by.shakhau.ps.auth.controller.dto.response.UserRoleNameResponse;
import by.shakhau.ps.auth.service.UserRoleService;
import by.shakhau.ps.core.controller.filter.SimpleAuthenticationFilter.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRoleControllerTest {

    @Mock
    private UserRoleService userRoleService;

    @InjectMocks
    private UserRoleController userRoleController;

    @Test
    @DisplayName("Роли пользователя: возвращает роли для переданного userId")
    void findUserRoles_whenUserIdProvided_shouldReturnRoleNames() {
        // given
        UUID userId = UUID.randomUUID();
        List<String> roleNames = List.of("ROLE_USER", "ROLE_ADMIN");
        when(userRoleService.findUserRoleNames(userId)).thenReturn(roleNames);

        // when
        ResponseEntity<UserRoleNameResponse> response = userRoleController.findUserRoles(userId);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().roleNames()).isEqualTo(roleNames);
    }

    @Test
    @DisplayName("Роли текущего пользователя: использует userId из principal")
    void findCurrentUserRoles_whenPrincipalProvided_shouldUsePrincipalId() {
        // given
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, sessionId);
        List<String> roleNames = List.of("ROLE_USER");
        when(userRoleService.findUserRoleNames(userId)).thenReturn(roleNames);

        // when
        ResponseEntity<UserRoleNameResponse> response =
                userRoleController.findCurrentUserRoles(principal);

        // then
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().roleNames()).isEqualTo(roleNames);
        verify(userRoleService).findUserRoleNames(userId);
    }

    @Test
    @DisplayName("Обновление ролей: передаёт роли в сервис и возвращает 204")
    void updateUserRole_whenRequestProvided_shouldDelegateToService() {
        // given
        UUID userId = UUID.randomUUID();
        AddUserRolesRequest request = new AddUserRolesRequest(List.of("ROLE_ADMIN"));

        // when
        ResponseEntity<Void> response = userRoleController.updateUserRole(userId, request);

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(userRoleService).updateUserRoles(userId, List.of("ROLE_ADMIN"));
    }

    @Test
    @DisplayName("Удаление роли: передаёт имя роли в сервис и возвращает 204")
    void deleteUserRole_whenRoleNameProvided_shouldDelegateToService() {
        // given
        UUID userId = UUID.randomUUID();

        // when
        ResponseEntity<Void> response = userRoleController.deleteUserRole(userId, "ROLE_ADMIN");

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(204);
        verify(userRoleService).deleteUserRole(userId, "ROLE_ADMIN");
    }
}
