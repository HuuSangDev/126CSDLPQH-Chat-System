package com.mongo.chatsystem.dto.response.user;

import com.mongo.chatsystem.entity.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private String id;
    private String username;
    private String email;
    private String displayName;
    private String avatar;
    private UserStatus status;
    private boolean isActive;
    private Set<String> roles;
    private Instant createdAt;
    private Instant updatedAt;
}

