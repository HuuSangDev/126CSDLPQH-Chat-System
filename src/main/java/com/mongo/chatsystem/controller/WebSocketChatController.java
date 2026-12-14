package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.entity.Conversation;
import com.mongo.chatsystem.entity.Participant;
import com.mongo.chatsystem.entity.User;
import com.mongo.chatsystem.repository.ConversationRepository;
import com.mongo.chatsystem.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Controller
@RequiredArgsConstructor
public class WebSocketChatController {

    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/chat.typing")
    public void handleTyping(@Payload Map<String, Object> payload, Principal principal) {
        if (principal == null || payload == null) {
            return;
        }

        Object convIdObj = payload.get("conversationId");
        if (!(convIdObj instanceof String conversationId) || conversationId.isBlank()) {
            return;
        }

        String senderId = principal.getName();
        Conversation conversation = conversationRepository.findById(conversationId).orElse(null);
        if (conversation == null || conversation.isDeleted() || conversation.getParticipants() == null) {
            return;
        }

        boolean isActiveMember = conversation.getParticipants().stream()
                .anyMatch(p -> senderId.equals(p.getUserId()) && p.getLeftAt() == null);
        if (!isActiveMember) {
            return;
        }

        User sender = userRepository.findById(senderId).orElse(null);
        String resolvedName = sender != null && sender.getDisplayName() != null && !sender.getDisplayName().isBlank()
                ? sender.getDisplayName()
                : (sender != null && sender.getUsername() != null ? sender.getUsername() : String.valueOf(payload.getOrDefault("userName", "")));
        Object payloadAvatar = payload.get("userAvatar");
        String resolvedAvatar = payloadAvatar instanceof String av && !av.isBlank()
                ? av
                : (sender != null ? sender.getAvatar() : null);

        Map<String, Object> event = new HashMap<>();
        event.put("type", "TYPING");
        event.put("conversationId", conversationId);
        event.put("userId", senderId);
        event.put("userName", resolvedName);
        if (resolvedAvatar != null) {
            event.put("userAvatar", resolvedAvatar);
        }
        event.put("isTyping", Boolean.TRUE.equals(payload.get("isTyping")));
        event.put("timestamp", Instant.now().toString());

        for (Participant p : conversation.getParticipants()) {
            if (p.getLeftAt() == null && !senderId.equals(p.getUserId())) {
                try {
                    messagingTemplate.convertAndSendToUser(p.getUserId(), "/queue/messages", event);
                } catch (Exception ex) {
                    log.debug("Lỗi gửi typing event tới user [{}]: {}", p.getUserId(), ex.getMessage());
                }
            }
        }
    }
}
