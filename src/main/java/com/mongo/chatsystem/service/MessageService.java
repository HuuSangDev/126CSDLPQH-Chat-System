package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;

public interface MessageService {
    MessageResponse sendMessage(String currentUserId,
                                String conversationId,
                                SendMessageRequest request);


    MessageListResponse getMessages(String currentUserId,
                                    String conversationId,
                                    String nextCursor,
                                    int limit);
}
