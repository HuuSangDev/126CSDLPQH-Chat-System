package com.mongo.chatsystem.dto.request.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefreshTokenRequest {

    private String refreshToken;

    /**
     * Fallback field if client sends 'token'.
     */
    private String token;

    public String getEffectiveToken() {
        if (refreshToken != null && !refreshToken.isBlank()) {
            return refreshToken.trim();
        }
        if (token != null && !token.isBlank()) {
            return token.trim();
        }
        return null;
    }
}
