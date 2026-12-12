package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.message.ForwardMessageRequest;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.ToggleReactionRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResponse;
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

    MessageResponse getMessageById(String currentUserId, String messageId);

    MessageResponse updateMessage(String currentUserId,
                                  String messageId,
                                  UpdateMessageRequest request);


    DeleteMessageResponse deleteMessage(String currentUserId,
                                        String messageId,
                                        String scope);

    MessageResponse toggleReaction(String currentUserId,
                                   String conversationId,
                                   String messageId,
                                   ToggleReactionRequest request);

    ForwardMessageResponse forwardMessage(String currentUserId,
                                          String messageId,
                                          ForwardMessageRequest request);

    MessageListResponse getReplies(String currentUserId,
                                   String messageId,
                                   String cursor,
                                   int limit);
}
