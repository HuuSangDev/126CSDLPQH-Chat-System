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
            if (p.getLeftAt() != null) {
                continue;
            }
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
            if (p.getLeftAt() != null) {
                continue;
            }
            try {
                messagingTemplate.convertAndSendToUser(p.getUserId(), USER_QUEUE_CONVERSATIONS, conversationEvent);
                log.debug("Đã gửi WebSocket conversation event tới user [{}] tại destination [{}]", p.getUserId(), USER_QUEUE_CONVERSATIONS);
            } catch (Exception ex) {
                log.error("Lỗi khi gửi WebSocket conversation event tới user [{}]: {}", p.getUserId(), ex.getMessage());
            }
        }
    }

    @Override
    public void sendMemberAddedEvent(Conversation conversation, Object memberAddedPayload) {
        broadcastToTopicAndUsers(conversation, memberAddedPayload, null, "member.added");
    }

    @Override
    public void sendMemberRemovedEvent(Conversation conversation, String removedUserId, Object memberRemovedPayload) {
        broadcastToTopicAndUsers(conversation, memberRemovedPayload, removedUserId, "member.removed");
    }

    @Override
    public void sendMemberUpdatedEvent(Conversation conversation, Object memberUpdatedPayload) {
        broadcastToTopicAndUsers(conversation, memberUpdatedPayload, null, "member.updated");
    }

    @Override
    public void sendUserQueueEvent(String userId, String destination, Object payload) {
        if (userId == null || destination == null) {
            return;
        }
        try {
            messagingTemplate.convertAndSendToUser(userId, destination, payload);
            log.debug("Đã gửi event tới user [{}] tại destination [{}]", userId, destination);
        } catch (Exception ex) {
            log.error("Lỗi khi gửi event tới user [{}]: {}", userId, ex.getMessage());
        }
    }

    private void broadcastToTopicAndUsers(Conversation conversation, Object payload, String extraUserId, String eventLabel) {
        if (conversation == null) {
            return;
        }

        try {
            messagingTemplate.convertAndSend("/topic/conversations/" + conversation.getId(), payload);
            log.debug("Đã phát WebSocket {} tới /topic/conversations/{}", eventLabel, conversation.getId());
        } catch (Exception ex) {
            log.error("Lỗi khi phát WebSocket topic {}: {}", eventLabel, ex.getMessage());
        }

        java.util.Set<String> sentUserIds = new java.util.HashSet<>();
        if (conversation.getParticipants() != null) {
            for (Participant p : conversation.getParticipants()) {
                if (p.getLeftAt() == null && sentUserIds.add(p.getUserId())) {
                    sendUserQueueEvent(p.getUserId(), USER_QUEUE_CONVERSATIONS, payload);
                }
            }
        }
        if (extraUserId != null && sentUserIds.add(extraUserId)) {
            sendUserQueueEvent(extraUserId, USER_QUEUE_CONVERSATIONS, payload);
        }
    }
}

