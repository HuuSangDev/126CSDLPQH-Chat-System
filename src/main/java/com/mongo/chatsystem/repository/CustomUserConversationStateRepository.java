package com.mongo.chatsystem.repository;

import com.mongo.chatsystem.dto.request.conversation.ConversationCursor;
import com.mongo.chatsystem.entity.UserConversationState;

import java.util.List;

public interface CustomUserConversationStateRepository {

    /**
     * Truy vấn danh sách trạng thái cuộc trò chuyện của user theo thứ tự ưu tiên:
     * pinned DESC, lastMessageAt DESC, _id DESC
     * Có hỗ trợ phân trang Cursor (Keyset Pagination) tối ưu.
     */
    List<UserConversationState> findStatesWithCursor(String userId, boolean archived, ConversationCursor cursor, int limit);
}

