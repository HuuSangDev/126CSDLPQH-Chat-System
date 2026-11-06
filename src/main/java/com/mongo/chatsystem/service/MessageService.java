package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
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

    MessageResponse updateMessage(String currentUserId,
                                  String messageId,
                                  UpdateMessageRequest request);


    DeleteMessageResponse deleteMessage(String currentUserId,
                                        String messageId,
                                        String scope);
}
