package com.mongo.chatsystem.service;

import com.mongo.chatsystem.service.impl.PresenceServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PresenceServiceImplTest {

    private PresenceServiceImpl presenceService;

    @BeforeEach
    void setUp() {
        presenceService = new PresenceServiceImpl();
    }

    @Test
    @DisplayName("Tracks multi-session connect and disconnect accurately")
    void testMultiSessionPresence() {
        assertFalse(presenceService.isOnline("u1"));

        presenceService.sessionConnected("u1", "s1");
        presenceService.sessionConnected("u1", "s2");
        assertTrue(presenceService.isOnline("u1"));

        presenceService.sessionDisconnected("u1", "s1");
        assertTrue(presenceService.isOnline("u1"), "User still has session s2 active");

        presenceService.sessionDisconnected("u1", "s2");
        assertFalse(presenceService.isOnline("u1"), "All sessions disconnected");
    }

    @Test
    @DisplayName("Batch lookup online statuses works for multiple users")
    void testGetOnlineStatuses() {
        presenceService.sessionConnected("u1", "s1");
        presenceService.updateStatus("u2", "away");

        Map<String, Boolean> statuses = presenceService.getOnlineStatuses(List.of("u1", "u2", "u3"));
        assertEquals(Boolean.TRUE, statuses.get("u1"));
        assertEquals(Boolean.TRUE, statuses.get("u2"));
        assertEquals(Boolean.FALSE, statuses.get("u3"));
    }
}
