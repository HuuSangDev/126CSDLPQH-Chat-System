package com.mongo.chatsystem.configuration;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.security.Principal;

/**
 * Đối tượng Principal lưu trong SecurityContext chứa cả userId và username bóc tách từ JWT token.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPrincipal implements Principal, Serializable {

    private String id;
    private String username;

    @Override
    public String getName() {
        return username;
    }
}

