package com.mongo.chatsystem.service.impl;

import com.mongo.chatsystem.service.PresenceService;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PresenceServiceImpl implements PresenceService {

    private final Map<String, Set<String>> userSessions = new ConcurrentHashMap<>();
    private final Map<String, String> userStatuses = new ConcurrentHashMap<>();

    @Override
    public void sessionConnected(String userId, String sessionId) {
        if (userId == null || sessionId == null) {
            return;
        }
        userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(sessionId);
        userStatuses.put(userId, "online");
    }

    @Override
    public void sessionDisconnected(String userId, String sessionId) {
        if (userId == null || sessionId == null) {
            return;
        }
        userSessions.computeIfPresent(userId, (k, sessions) -> {
            sessions.remove(sessionId);
            if (sessions.isEmpty()) {
                userStatuses.put(userId, "offline");
                return null;
            }
            return sessions;
        });
    }

    @Override
    public void updateStatus(String userId, String status) {
        if (userId == null || status == null) {
            return;
        }
        String normalized = status.trim().toLowerCase();
        userStatuses.put(userId, normalized);
        if ("offline".equals(normalized)) {
            userSessions.remove(userId);
        }
    }

    @Override
    public boolean isOnline(String userId) {
        if (userId == null) {
            return false;
        }
        Set<String> sessions = userSessions.get(userId);
        if (sessions != null && !sessions.isEmpty()) {
            String status = userStatuses.getOrDefault(userId, "online");
            return !"offline".equalsIgnoreCase(status);
        }
        String status = userStatuses.get(userId);
        return "online".equalsIgnoreCase(status) || "away".equalsIgnoreCase(status) || "busy".equalsIgnoreCase(status);
    }

    @Override
    public String getStatus(String userId) {
        if (userId == null) {
            return "offline";
        }
        return userStatuses.getOrDefault(userId, isOnline(userId) ? "online" : "offline");
    }

    @Override
    public Map<String, Boolean> getOnlineStatuses(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Boolean> result = new HashMap<>(userIds.size());
        for (String userId : userIds) {
            result.put(userId, isOnline(userId));
        }
        return result;
    }
}
