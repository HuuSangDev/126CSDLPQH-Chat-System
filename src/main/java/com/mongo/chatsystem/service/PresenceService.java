package com.mongo.chatsystem.service;

import java.util.Collection;
import java.util.Map;

public interface PresenceService {

    void sessionConnected(String userId, String sessionId);

    void sessionDisconnected(String userId, String sessionId);

    void updateStatus(String userId, String status);

    boolean isOnline(String userId);

    String getStatus(String userId);

    Map<String, Boolean> getOnlineStatuses(Collection<String> userIds);
}
