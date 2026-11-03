package com.mongo.chatsystem.dto.request.conversation;

import com.mongo.chatsystem.entity.ConversationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateConversationRequest {

    /**
     * Danh sách ID của các thành viên muốn thêm vào cuộc trò chuyện (không bao gồm người tạo A).
     * Nếu có 1 ID -> Tạo cuộc trò chuyện 1-1 (DIRECT).
     * Nếu có > 1 ID -> Tạo nhóm chat (GROUP).
     */
    private List<String> memberIds;

    /**
     * Trường tùy chọn nếu client gửi 1 userId đơn lẻ cho DIRECT chat.
     */
    private String userId;

    /**
     * Loại cuộc trò chuyện (tùy chọn: DIRECT hoặc GROUP). Tự động suy luận nếu bỏ trống.
     */
    private ConversationType type;

    /**
     * Tên nhóm (bắt buộc khi tạo nhóm GROUP).
     */
    private String name;

    /**
     * Ảnh đại diện nhóm.
     */
    private String avatar;

    public Set<String> getTargetMemberIds() {
        Set<String> set = new HashSet<>();
        if (memberIds != null) {
            set.addAll(memberIds);
        }
        if (userId != null && !userId.isBlank()) {
            set.add(userId);
        }
        return set;
    }
}

