package com.mongo.chatsystem.dto.response.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthenticationResponse {

    private String accessToken;
    private String refreshToken;
    private boolean authenticated;
    private Date expiryTime;

    /**
     * Backward-compatible alias for accessToken.
     */
    @JsonIgnore
    public String getToken() {
        return accessToken;
    }
}
