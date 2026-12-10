package by.shakhau.ps.auth.controller.dto.request;

import jakarta.validation.constraints.NotBlank;

public record KeycloakCallbackRequest(

        @NotBlank(message = "Authorization code must not be blank")
        String code,

        String codeVerifier,

        @NotBlank(message = "Redirect URI must not be blank")
        String redirectUri,

        String mode
) {
        public boolean isServerSession() {
                return "session".equalsIgnoreCase(mode);
        }
}
