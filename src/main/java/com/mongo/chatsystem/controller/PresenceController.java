package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.service.PresenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class PresenceController {

    private final PresenceService presenceService;

    @MessageMapping("/presence.update")
    public void updatePresence(@Payload Map<String, Object> payload, Principal principal) {
        if (principal == null || payload == null) {
            return;
        }
        Object statusObj = payload.get("status");
        if (statusObj instanceof String status) {
            presenceService.updateStatus(principal.getName(), status);
        }
    }
}
