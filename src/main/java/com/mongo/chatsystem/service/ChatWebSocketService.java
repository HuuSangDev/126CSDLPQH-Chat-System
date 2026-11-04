package com.mongo.chatsystem.service;

import com.mongo.chatsystem.entity.Conversation;

public interface ChatWebSocketService {

    /**
     * Bắn event tin nhắn mới tới toàn bộ thành viên trong cuộc trò chuyện (bao gồm cả sender để sync đa thiết bị).
     * Destination: /user/{userId}/queue/messages (phía client subscribe: /user/queue/messages)
     */
    void sendNewMessageEvent(Conversation conversation, Object messageEvent);

    /**
     * Bắn event cập nhật thông tin nhóm hoặc giải tán hội thoại tới các thành viên.
     * Destination: /user/{userId}/queue/conversations (phía client subscribe: /user/queue/conversations)
     */
    void sendConversationEvent(Conversation conversation, Object conversationEvent);
}

