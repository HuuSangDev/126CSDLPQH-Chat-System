package com.mongo.chatsystem.dto.request.user;

import com.mongo.chatsystem.entity.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserUpdateRequest {

    private String displayName;

    private String avatar;

    private UserStatus status;

    private Boolean isActive;
}

