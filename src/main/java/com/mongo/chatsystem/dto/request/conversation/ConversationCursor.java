package com.mongo.chatsystem.dto.request.conversation;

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
 * Keyset Cursor mã hóa và giải mã thông tin phân trang:
 * [pinned]_[lastMessageAtMillis]_[id]
 * Không phụ thuộc vào thư viện bên ngoài (Jackson ObjectMapper), đảm bảo tương thích 100%
 * và hiệu năng giải mã cực nhanh (O(1)).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationCursor {

    private boolean pinned;
    private Instant lastMessageAt;
    private String id;

    public String toBase64() {
        try {
            long millis = lastMessageAt != null ? lastMessageAt.toEpochMilli() : 0L;
            String raw = (pinned ? "1" : "0") + "_" + millis + "_" + (id != null ? id : "");
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_CURSOR);
        }
    }

    public static ConversationCursor fromBase64(String base64Cursor) {
        if (base64Cursor == null || base64Cursor.isBlank()) {
            return null;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(base64Cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = decoded.split("_", 3);
            if (parts.length < 3) {
                throw new AppException(ErrorCode.INVALID_CURSOR);
            }
            boolean pinned = "1".equals(parts[0]);
            long millis = Long.parseLong(parts[1]);
            Instant lastMessageAt = millis > 0 ? Instant.ofEpochMilli(millis) : null;
            String id = parts[2];

            return ConversationCursor.builder()
                    .pinned(pinned)
                    .lastMessageAt(lastMessageAt)
                    .id(id)
                    .build();
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_CURSOR);
        }
    }
}
