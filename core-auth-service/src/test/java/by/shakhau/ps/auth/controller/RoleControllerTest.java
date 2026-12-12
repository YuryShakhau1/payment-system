package by.shakhau.ps.auth.controller;

import by.shakhau.ps.auth.controller.dto.response.UserRoleNameResponse;
import by.shakhau.ps.auth.service.RoleService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleControllerTest {

    @Mock
    private RoleService roleService;

    @InjectMocks
    private RoleController roleController;

    @Test
    @DisplayName("Все роли: возвращает список имён ролей из сервиса")
    void findAllRoles_shouldReturnRoleNames() {
        // given
        List<String> roleNames = List.of("ROLE_USER", "ROLE_ADMIN");
        when(roleService.findAllRoleNames()).thenReturn(roleNames);

        // when
        ResponseEntity<UserRoleNameResponse> response = roleController.findAllRoles();

        // then
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().roleNames()).isEqualTo(roleNames);
    }
}
