package com.mongo.chatsystem.service.impl;

import com.mongo.chatsystem.entity.Conversation;
import com.mongo.chatsystem.entity.Participant;
import com.mongo.chatsystem.service.ChatWebSocketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatWebSocketServiceImpl implements ChatWebSocketService {

    private final SimpMessagingTemplate messagingTemplate;

    public static final String USER_QUEUE_MESSAGES = "/queue/messages";
    public static final String USER_QUEUE_CONVERSATIONS = "/queue/conversations";

    @Override
    public void sendNewMessageEvent(Conversation conversation, Object messageEvent) {
        if (conversation == null || conversation.getParticipants() == null) {
            return;
        }

        for (Participant p : conversation.getParticipants()) {
            try {
                messagingTemplate.convertAndSendToUser(p.getUserId(), USER_QUEUE_MESSAGES, messageEvent);
                log.debug("Đã gửi WebSocket message event tới user [{}] tại destination [{}]", p.getUserId(), USER_QUEUE_MESSAGES);
            } catch (Exception ex) {
                log.error("Lỗi khi gửi WebSocket message tới user [{}]: {}", p.getUserId(), ex.getMessage());
            }
        }
    }

    @Override
    public void sendConversationEvent(Conversation conversation, Object conversationEvent) {
        if (conversation == null || conversation.getParticipants() == null) {
            return;
        }

        for (Participant p : conversation.getParticipants()) {
            try {
                messagingTemplate.convertAndSendToUser(p.getUserId(), USER_QUEUE_CONVERSATIONS, conversationEvent);
                log.debug("Đã gửi WebSocket conversation event tới user [{}] tại destination [{}]", p.getUserId(), USER_QUEUE_CONVERSATIONS);
            } catch (Exception ex) {
                log.error("Lỗi khi gửi WebSocket conversation event tới user [{}]: {}", p.getUserId(), ex.getMessage());
            }
        }
    }
}

