package by.shakhau.ps.auth.integration;

import by.shakhau.ps.auth.controller.dto.request.LoginRequest;
import by.shakhau.ps.auth.model.UserCredential;
import by.shakhau.ps.auth.service.RefreshTokenService;
import by.shakhau.ps.auth.service.impl.JwtService.TokenInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.Cookie;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static by.shakhau.ps.core.controller.filter.SimpleAuthenticationFilter.SESSION_ID_HEADER;
import static by.shakhau.ps.core.controller.filter.SimpleAuthenticationFilter.USER_ID_HEADER;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerIT extends AbstractIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @Test
    void shouldLogin() throws Exception {
        UserCredential user = createUser();

        when(jwtService.generateAccessToken(user.getUserId())).thenReturn(
                new TokenInfo("access-token", UUID.randomUUID().toString()));
        when(jwtService.generateRefreshToken(eq(user.getUserId()), any()))
                .thenReturn("refresh-token");
        when(securityProps.getAccessExpiration()).thenReturn(30L);
        when(securityProps.getRefreshExpiration()).thenReturn(60L);

        LoginRequest request = new LoginRequest(
                user.getEmail(),
                new StringBuilder("Password1!"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent())

                .andExpect(cookie().value("accessToken", "access-token"))
                .andExpect(cookie().httpOnly("accessToken", true))
                .andExpect(cookie().secure("accessToken", true))
                .andExpect(cookie().path("accessToken", "/"))
                .andExpect(cookie().maxAge("accessToken", (int) securityProps.getAccessExpiration()))

                .andExpect(cookie().value("refreshToken", "refresh-token"))
                .andExpect(cookie().httpOnly("refreshToken", true))
                .andExpect(cookie().secure("refreshToken", true))
                .andExpect(cookie().path("refreshToken", "/auth/token/refresh"))
                .andExpect(cookie().maxAge("refreshToken", (int) securityProps.getRefreshExpiration()));

        verify(refreshTokenService).save(user.getUserId(), "refresh-token");
    }

    @Test
    void shouldReturnUnauthorizedWhenPasswordIsWrong() throws Exception {
        UserCredential user = createUser();

        LoginRequest request = new LoginRequest(
                user.getEmail(),
                new StringBuilder("WrongPassword"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRefreshToken() throws Exception {
        UUID userId = UUID.fromString(USER_ID);
        UUID sessionId = UUID.randomUUID();

        Claims claims = jwtService.getClaims("refresh-token");
        when(claims.get("session_id")).thenReturn(sessionId.toString());

        when(jwtService.isTokenValid("refresh-token")).thenReturn(true);

        when(securityProps.getAccessExpiration()).thenReturn(30L);
        when(securityProps.getRefreshExpiration()).thenReturn(60L);

        when(refreshTokenService.findTokenHashByUserIdAndSessionId(userId, sessionId))
                .thenReturn(DigestUtils.sha256Hex("refresh-token"));
        when(jwtService.generateAccessToken(userId, sessionId.toString())).thenReturn(
                new TokenInfo("new-access", sessionId.toString()));
        when(jwtService.generateRefreshToken(userId, sessionId.toString())).thenReturn("new-refresh");

        mockMvc.perform(post("/auth/token/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("refreshToken", "refresh-token")))
                .andExpect(status().isNoContent())

                .andExpect(cookie().value("accessToken", "new-access"))
                .andExpect(cookie().httpOnly("accessToken", true))
                .andExpect(cookie().secure("accessToken", true))
                .andExpect(cookie().path("accessToken", "/"))
                .andExpect(cookie().maxAge("accessToken", (int) securityProps.getAccessExpiration()))

                .andExpect(cookie().value("refreshToken", "new-refresh"))
                .andExpect(cookie().httpOnly("refreshToken", true))
                .andExpect(cookie().secure("refreshToken", true))
                .andExpect(cookie().path("refreshToken", "/auth/token/refresh"))
                .andExpect(cookie().maxAge("refreshToken", (int) securityProps.getRefreshExpiration()));

        verify(refreshTokenService)
                .updateToken(userId, sessionId, "new-refresh");
    }

    @Test
    void shouldLogout() throws Exception {
        UUID userId = UUID.fromString(USER_ID);
        UUID sessionId = UUID.randomUUID();

        mockMvc.perform(post("/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_ID_HEADER, userId)
                        .header(SESSION_ID_HEADER, sessionId))
                .andExpect(status().isNoContent())
                .andExpect(cookie().value("accessToken", ""))
                .andExpect(cookie().maxAge("accessToken", 0))
                .andExpect(cookie().value("refreshToken", ""))
                .andExpect(cookie().maxAge("refreshToken", 0));

        verify(refreshTokenService).deleteByUserIdAndSessionId(userId, sessionId);
    }

    @Test
    void shouldLogoutAll() throws Exception {
        UUID userId = UUID.fromString(USER_ID);

        mockMvc.perform(post("/auth/logout/all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_ID_HEADER, userId)
                        .header(SESSION_ID_HEADER, SESSION_ID))
                .andExpect(status().isNoContent())
                .andExpect(cookie().value("accessToken", ""))
                .andExpect(cookie().maxAge("accessToken", 0))
                .andExpect(cookie().value("refreshToken", ""))
                .andExpect(cookie().maxAge("refreshToken", 0));

        verify(refreshTokenService).deleteByUserId(userId);
    }
}
