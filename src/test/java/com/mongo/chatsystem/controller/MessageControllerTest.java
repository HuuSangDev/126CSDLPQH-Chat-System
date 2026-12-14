package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.configuration.UserPrincipal;
import com.mongo.chatsystem.dto.request.conversation.MarkReadRequest;
import com.mongo.chatsystem.dto.request.message.ForwardMessageRequest;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.ToggleReactionRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResultItem;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.dto.response.message.ReactionResponse;
import com.mongo.chatsystem.entity.MessageType;
import com.mongo.chatsystem.exception.GlobalExceptionHandler;
import com.mongo.chatsystem.service.ConversationService;
import com.mongo.chatsystem.service.MessageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MessageControllerTest {

    private MockMvc mockMvc;

    @Mock
    private MessageService messageService;

    @Mock
    private ConversationService conversationService;

    @Spy
    private SecurityUserProvider securityUserProvider;

    @InjectMocks
    private MessageController messageController;

    private static final String USER_ID = "user_A_id";
    private static final String CONV_ID = "conv_123";
    private static final String MSG_ID = "msg_456";

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(messageController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        UserPrincipal principal = new UserPrincipal(USER_ID, "usera");
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, Collections.emptyList()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{conversationId}/messages - Send message success")
    void testSendMessage_Success() throws Exception {
        MessageResponse response = new MessageResponse(
                MSG_ID,
                CONV_ID,
                USER_ID,
                "cmsg_111",
                1L,
                MessageType.TEXT,
                "Xin chao",
                null,
                false,
                false,
                Instant.now(),
                Instant.now()
        );

        when(messageService.sendMessage(eq(USER_ID), eq(CONV_ID), any(SendMessageRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/conversations/{conversationId}/messages", CONV_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "clientMsgId": "cmsg_111",
                                    "type": "TEXT",
                                    "content": "Xin chao"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.id").value(MSG_ID))
                .andExpect(jsonPath("$.result.content").value("Xin chao"));
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{conversationId}/messages - Missing clientMsgId returns 400")
    void testSendMessage_MissingClientMsgId_BadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/conversations/{conversationId}/messages", CONV_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "clientMsgId": "",
                                    "type": "TEXT",
                                    "content": "Xin chao"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/v1/conversations/{conversationId}/messages - Get messages success")
    void testGetMessages_Success() throws Exception {
        MessageResponse item = new MessageResponse(
                MSG_ID,
                CONV_ID,
                USER_ID,
                "cmsg_111",
                1L,
                MessageType.TEXT,
                "Xin chao",
                null,
                false,
                false,
                Instant.now(),
                Instant.now()
        );

        MessageListResponse listResponse = new MessageListResponse(List.of(item), null, false);

        when(messageService.getMessages(eq(USER_ID), eq(CONV_ID), eq(null), anyInt()))
                .thenReturn(listResponse);

        mockMvc.perform(get("/api/v1/conversations/{conversationId}/messages", CONV_ID)
                        .param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.items[0].id").value(MSG_ID))
                .andExpect(jsonPath("$.result.hasNext").value(false));
    }

    @Test
    @DisplayName("PATCH /api/v1/messages/{messageId} - Update message success")
    void testUpdateMessage_Success() throws Exception {
        MessageResponse response = new MessageResponse(
                MSG_ID,
                CONV_ID,
                USER_ID,
                "cmsg_111",
                1L,
                MessageType.TEXT,
                "Noi dung moi",
                null,
                true,
                false,
                Instant.now(),
                Instant.now()
        );

        when(messageService.updateMessage(eq(USER_ID), eq(MSG_ID), any(UpdateMessageRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/api/v1/messages/{messageId}", MSG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "content": "Noi dung moi"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.id").value(MSG_ID))
                .andExpect(jsonPath("$.result.content").value("Noi dung moi"))
                .andExpect(jsonPath("$.result.edited").value(true));
    }

    @Test
    @DisplayName("PATCH /api/v1/messages/{messageId} - Blank content returns 400")
    void testUpdateMessage_BlankContent_BadRequest() throws Exception {
        mockMvc.perform(patch("/api/v1/messages/{messageId}", MSG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "content": ""
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("DELETE /api/v1/messages/{messageId} - Delete for me (scope=me)")
    void testDeleteMessage_ScopeMe() throws Exception {
        DeleteMessageResponse response = new DeleteMessageResponse(MSG_ID, CONV_ID, "me", false, null);

        when(messageService.deleteMessage(eq(USER_ID), eq(MSG_ID), eq("me")))
                .thenReturn(response);

        mockMvc.perform(delete("/api/v1/messages/{messageId}", MSG_ID)
                        .param("scope", "me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.scope").value("me"))
                .andExpect(jsonPath("$.result.deleted").value(false));
    }

    @Test
    @DisplayName("DELETE /api/v1/messages/{messageId} - Delete for all (scope=all)")
    void testDeleteMessage_ScopeAll() throws Exception {
        Instant now = Instant.now();
        DeleteMessageResponse response = new DeleteMessageResponse(MSG_ID, CONV_ID, "all", true, now);

        when(messageService.deleteMessage(eq(USER_ID), eq(MSG_ID), eq("all")))
                .thenReturn(response);

        mockMvc.perform(delete("/api/v1/messages/{messageId}", MSG_ID)
                        .param("scope", "all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.scope").value("all"))
                .andExpect(jsonPath("$.result.deleted").value(true));
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{id}/messages/{msgId}/reactions - Toggle reaction success")
    void testToggleReaction_Success() throws Exception {
        MessageResponse response = new MessageResponse(
                MSG_ID,
                CONV_ID,
                USER_ID,
                "cmsg_111",
                1L,
                MessageType.TEXT,
                "Xin chao",
                null,
                false,
                false,
                Instant.now(),
                Instant.now(),
                List.of(new ReactionResponse("👍", 1, List.of(USER_ID), true))
        );

        when(messageService.toggleReaction(eq(USER_ID), eq(CONV_ID), eq(MSG_ID), any(ToggleReactionRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/conversations/{conversationId}/messages/{messageId}/reactions", CONV_ID, MSG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emoji\": \"👍\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.reactions[0].emoji").value("👍"))
                .andExpect(jsonPath("$.result.reactions[0].count").value(1))
                .andExpect(jsonPath("$.result.reactions[0].reactedByMe").value(true));
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{id}/messages/{msgId}/reactions - Blank emoji returns 400")
    void testToggleReaction_BlankEmoji_BadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/conversations/{conversationId}/messages/{messageId}/reactions", CONV_ID, MSG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emoji\": \"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{id}/messages/read - Delegates to ConversationService.markAsRead")
    void testMarkMessagesRead_Success() throws Exception {
        MarkReadResponse response = MarkReadResponse.builder()
                .conversationId(CONV_ID)
                .lastReadSeq(10L)
                .unreadCount(0L)
                .build();

        when(conversationService.markAsRead(eq(USER_ID), eq(CONV_ID), any(MarkReadRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/conversations/{conversationId}/messages/read", CONV_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"upToSeq\": 10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.lastReadSeq").value(10))
                .andExpect(jsonPath("$.result.unreadCount").value(0));
    }

    @Test
    @DisplayName("GET /api/v1/messages/{messageId} - Retrieve message detail")
    void testGetMessageById_Success() throws Exception {
        MessageResponse response = new MessageResponse(
                MSG_ID,
                CONV_ID,
                USER_ID,
                "cmsg_111",
                5L,
                MessageType.TEXT,
                "Chi tiết tin nhắn",
                null,
                false,
                false,
                Instant.now(),
                Instant.now()
        );

        when(messageService.getMessageById(USER_ID, MSG_ID)).thenReturn(response);

        mockMvc.perform(get("/api/v1/messages/{messageId}", MSG_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.id").value(MSG_ID))
                .andExpect(jsonPath("$.result.seq").value(5))
                .andExpect(jsonPath("$.result.content").value("Chi tiết tin nhắn"));
    }

    @Test
    @DisplayName("POST /api/v1/messages/{messageId}/forward - Forward message to multiple conversations")
    void testForwardMessage_Success() throws Exception {
        ForwardMessageResponse response = new ForwardMessageResponse(
                MSG_ID,
                2,
                1,
                1,
                List.of(
                        new ForwardMessageResultItem("conv_1", true, null, null),
                        new ForwardMessageResultItem("conv_2", false, null, "Unauthorized")
                )
        );

        when(messageService.forwardMessage(eq(USER_ID), eq(MSG_ID), any(ForwardMessageRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/messages/{messageId}/forward", MSG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversationIds\": [\"conv_1\", \"conv_2\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.successCount").value(1))
                .andExpect(jsonPath("$.result.failureCount").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/messages/{messageId}/replies - Get paginated replies")
    void testGetReplies_Success() throws Exception {
        MessageListResponse response = new MessageListResponse(Collections.emptyList(), "12", true);

        when(messageService.getReplies(USER_ID, MSG_ID, null, 20)).thenReturn(response);

        mockMvc.perform(get("/api/v1/messages/{messageId}/replies", MSG_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.hasNext").value(true))
                .andExpect(jsonPath("$.result.nextCursor").value("12"));
    }
}

