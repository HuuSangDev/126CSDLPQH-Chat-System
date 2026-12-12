package com.mongo.chatsystem.dto.request.conversation;

import com.mongo.chatsystem.entity.ParticipantRole;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

/**
 * Keyset Cursor cho danh sách thành viên nhóm:
 * [rolePriority]_[joinedAtMillis]_[userId]
 * rolePriority: OWNER = 0, ADMIN = 1, MEMBER = 2
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberCursor {

    private int rolePriority;
    private long joinedAtMillis;
    private String userId;

    public static int getRolePriority(ParticipantRole role) {
        if (role == null) {
            return 2;
        }
        return switch (role) {
            case OWNER -> 0;
            case ADMIN -> 1;
            case MEMBER -> 2;
        };
    }

    public String toBase64() {
        try {
            String raw = rolePriority + "_" + joinedAtMillis + "_" + (userId != null ? userId : "");
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_CURSOR);
        }
    }

    public static MemberCursor fromBase64(String base64Cursor) {
        if (base64Cursor == null || base64Cursor.isBlank()) {
            return null;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(base64Cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = decoded.split("_", 3);
            if (parts.length < 3 || parts[2].isBlank()) {
                throw new AppException(ErrorCode.INVALID_CURSOR);
            }
            int rolePriority = Integer.parseInt(parts[0]);
            long joinedAtMillis = Long.parseLong(parts[1]);
            String userId = parts[2];

            return MemberCursor.builder()
                    .rolePriority(rolePriority)
                    .joinedAtMillis(joinedAtMillis)
                    .userId(userId)
                    .build();
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_CURSOR);
        }
    }

    public static long toMillis(Instant joinedAt) {
        return joinedAt != null ? joinedAt.toEpochMilli() : 0L;
    }
}
