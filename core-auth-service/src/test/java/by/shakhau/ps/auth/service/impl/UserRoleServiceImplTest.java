package by.shakhau.ps.auth.service.impl;

import by.shakhau.ps.auth.model.Role;
import by.shakhau.ps.auth.repository.UserCredentialRepository;
import by.shakhau.ps.auth.service.RoleService;
import by.shakhau.ps.auth.service.impl.UserRoleServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserRoleServiceImplTest {

    @Mock
    private RoleService roleService;

    @Mock
    private UserCredentialRepository repository;

    @InjectMocks
    private UserRoleServiceImpl service;

    @Test
    void shouldReturnUserRolesWhenFindUserRoleNamesIsCalled() {
        UUID userId = UUID.randomUUID();
        List<String> roles = List.of("ROLE_USER", "ROLE_ADMIN");

        when(roleService.findNamesByUserId(userId)).thenReturn(roles);

        List<String> result = service.findUserRoleNames(userId);

        assertEquals(roles, result);
        verify(roleService).findNamesByUserId(userId);
    }

    @Test
    void shouldAddUserRoleWhenRoleIdIsProvided() {
        UUID userId = UUID.randomUUID();
        Long roleId = 1L;

        service.addUserRole(userId, roleId);

        verify(repository).addUserRole(userId, roleId);
        verifyNoInteractions(roleService);
    }

    @Test
    void shouldAddUserRoleWhenRoleNameIsProvided() {
        UUID userId = UUID.randomUUID();

        String roleName = "ROLE_USER";
        Long roleId = 1L;

        when(roleService.findIdByName(roleName)).thenReturn(roleId);

        service.addUserRole(userId, roleName);

        verify(roleService).findIdByName(roleName);
        verify(repository).addUserRole(userId, roleId);
    }


    @Test
    void shouldAddAllUserRolesWhenRoleNamesAreProvided() {
        UUID userId = UUID.randomUUID();
        var userRole = new Role(1L, "ROLE_USER");
        var adminRole = new Role(2L, "ROLE_ADMIN");
        List<Role> roles = List.of(userRole, adminRole);

        when(roleService.findAll()).thenReturn(roles);
        when(roleService.findByUserId(userId)).thenReturn(List.of(userRole));

        service.updateUserRoles(userId, List.of("ROLE_ADMIN"));

        verify(roleService).findAll();
        verify(roleService).findByUserId(userId);
        verify(repository).addUserRole(userId, 2L);
        verify(repository).deleteUserRoles(userId, List.of(1L));
    }

    @Test
    void shouldDeleteUserRoleWhenRoleNameIsProvided() {
        UUID userId = UUID.randomUUID();
        String roleName = "ROLE_ADMIN";
        Long roleId = 2L;

        when(roleService.findIdByName(roleName)).thenReturn(roleId);

        service.deleteUserRole(userId, roleName);

        verify(roleService).findIdByName(roleName);
        verify(repository).deleteUserRole(userId, roleId);
    }

    @Test
    @DisplayName("Обновление ролей: при пустом списке удаляет все роли пользователя")
    void updateUserRoles_whenEmptyRoleNames_shouldDeleteAllUserRoles() {
        // given
        UUID userId = UUID.randomUUID();
        Role userRole = new Role(1L, "ROLE_USER");
        Role adminRole = new Role(2L, "ROLE_ADMIN");
        when(roleService.findByUserId(userId)).thenReturn(List.of(userRole, adminRole));
        when(roleService.findAll()).thenReturn(List.of(userRole, adminRole));

        // when
        service.updateUserRoles(userId, List.of());

        // then
        verify(repository).deleteUserRoles(userId, List.of(1L, 2L));
        verify(repository, never()).addUserRole(any(), any());
    }

    @Test
    @DisplayName("Обновление ролей: игнорирует неизвестное имя роли")
    void updateUserRoles_whenRoleNameUnknown_shouldIgnoreUnknownRole() {
        // given
        UUID userId = UUID.randomUUID();
        Role userRole = new Role(1L, "ROLE_USER");
        when(roleService.findByUserId(userId)).thenReturn(List.of());
        when(roleService.findAll()).thenReturn(List.of(userRole));

        // when
        service.updateUserRoles(userId, List.of("ROLE_UNKNOWN"));

        // then
        verify(repository).deleteUserRoles(userId, List.of());
        verify(repository, never()).addUserRole(any(), any());
    }

    @Test
    @DisplayName("Обновление ролей: не добавляет роль, которая уже есть у пользователя")
    void updateUserRoles_whenRoleAlreadyAssigned_shouldNotAddRoleAgain() {
        // given
        UUID userId = UUID.randomUUID();
        Role userRole = new Role(1L, "ROLE_USER");
        when(roleService.findByUserId(userId)).thenReturn(List.of(userRole));
        when(roleService.findAll()).thenReturn(List.of(userRole));

        // when
        service.updateUserRoles(userId, List.of("ROLE_USER"));

        // then
        verify(repository).deleteUserRoles(userId, List.of());
        verify(repository, never()).addUserRole(any(), any());
    }
}
