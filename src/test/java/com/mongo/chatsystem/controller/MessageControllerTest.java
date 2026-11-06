package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.configuration.UserPrincipal;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.entity.MessageType;
import com.mongo.chatsystem.exception.GlobalExceptionHandler;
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
}

