package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.configuration.UserPrincipal;
import com.mongo.chatsystem.dto.request.conversation.AddMembersRequest;
import com.mongo.chatsystem.dto.request.conversation.CreateConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateGroupConversationRequest;
import com.mongo.chatsystem.dto.response.conversation.AddMembersResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationDetailResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSettingsResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSummaryResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.OtherUserResponse;
import com.mongo.chatsystem.dto.response.conversation.ParticipantResponse;
import com.mongo.chatsystem.entity.ConversationType;
import com.mongo.chatsystem.entity.ParticipantRole;
import com.mongo.chatsystem.exception.GlobalExceptionHandler;
import com.mongo.chatsystem.service.ConversationService;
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

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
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
class ConversationControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ConversationService conversationService;

    @Spy
    private SecurityUserProvider securityUserProvider;

    @InjectMocks
    private ConversationController conversationController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(conversationController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        UserPrincipal principal = new UserPrincipal("user_A_id", "usera");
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
    @DisplayName("POST /api/v1/conversations - Create conversation")
    void testCreateConversation() throws Exception {
        ConversationResponse response = ConversationResponse.builder()
                .id("conv_123")
                .type(ConversationType.DIRECT)
                .createdBy("user_A_id")
                .participants(List.of(
                        ParticipantResponse.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        ParticipantResponse.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        when(conversationService.createConversation(eq("user_A_id"), any(CreateConversationRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"memberIds\": [\"user_B_id\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.id").value("conv_123"));
    }

    @Test
    @DisplayName("GET /api/v1/conversations - Cursor Pagination list")
    void testGetConversations() throws Exception {
        ConversationSummaryResponse item = ConversationSummaryResponse.builder()
                .id("conv_001")
                .type(ConversationType.DIRECT)
                .name("User B")
                .unreadCount(3L)
                .pinned(true)
                .build();

        ConversationListResponse listResponse = ConversationListResponse.builder()
                .items(List.of(item))
                .nextCursor("eyJwaW5uZWQiOnRydWV9")
                .hasNext(true)
                .build();

        when(conversationService.getConversations(eq("user_A_id"), any(), anyInt(), anyBoolean()))
                .thenReturn(listResponse);

        mockMvc.perform(get("/api/v1/conversations")
                        .param("limit", "10")
                        .param("archived", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.items[0].id").value("conv_001"))
                .andExpect(jsonPath("$.result.items[0].name").value("User B"))
                .andExpect(jsonPath("$.result.hasNext").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/conversations/{id} - Get Conversation Detail")
    void testGetConversationDetail() throws Exception {
        ConversationDetailResponse detail = ConversationDetailResponse.builder()
                .id("conv_001")
                .type(ConversationType.DIRECT)
                .otherUser(OtherUserResponse.builder().id("user_B_id").displayName("User B").build())
                .memberCount(2)
                .myRole(ParticipantRole.MEMBER)
                .settings(ConversationSettingsResponse.builder().pinned(true).muted(false).build())
                .lastReadSeq(145L)
                .lastSeq(150L)
                .build();

        when(conversationService.getConversationDetail("user_A_id", "conv_001"))
                .thenReturn(detail);

        mockMvc.perform(get("/api/v1/conversations/conv_001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.id").value("conv_001"))
                .andExpect(jsonPath("$.result.otherUser.displayName").value("User B"));
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id} - Update Group Conversation")
    void testUpdateGroupConversation() throws Exception {
        ConversationDetailResponse detail = ConversationDetailResponse.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .name("New Group Name")
                .description("Updated description")
                .memberCount(3)
                .myRole(ParticipantRole.OWNER)
                .build();

        when(conversationService.updateGroupConversation(eq("user_A_id"), eq("conv_002"), any(UpdateGroupConversationRequest.class)))
                .thenReturn(detail);

        mockMvc.perform(patch("/api/v1/conversations/conv_002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"New Group Name\", \"description\": \"Updated description\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.name").value("New Group Name"));
    }

    @Test
    @DisplayName("DELETE /api/v1/conversations/{id} - Delete or Hide Conversation")
    void testDeleteOrHideConversation() throws Exception {
        DeleteConversationResponse deleteResponse = DeleteConversationResponse.builder()
                .conversationId("conv_001")
                .type(ConversationType.DIRECT)
                .action("HIDDEN")
                .hidden(true)
                .deleted(false)
                .build();

        when(conversationService.deleteOrHideConversation("user_A_id", "conv_001"))
                .thenReturn(deleteResponse);

        mockMvc.perform(delete("/api/v1/conversations/conv_001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.conversationId").value("conv_001"))
                .andExpect(jsonPath("$.result.action").value("HIDDEN"))
                .andExpect(jsonPath("$.result.hidden").value(true));
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{id}/members - Add members successfully")
    void testAddMembersSuccess() throws Exception {
        AddMembersResponse response = AddMembersResponse.builder()
                .added(List.of(
                        ParticipantResponse.builder().userId("user_C_id").role(ParticipantRole.MEMBER).build()
                ))
                .skipped(Collections.emptyList())
                .totalMembers(3)
                .build();

        when(conversationService.addMembers(eq("user_A_id"), eq("conv_group_01"), any(AddMembersRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/conversations/conv_group_01/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\": [\"user_C_id\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.totalMembers").value(3))
                .andExpect(jsonPath("$.result.added[0].userId").value("user_C_id"));
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{id}/members - Empty userIds validation error")
    void testAddMembersEmptyValidation() throws Exception {
        mockMvc.perform(post("/api/v1/conversations/conv_group_01/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\": []}"))
                .andExpect(status().isBadRequest());
    }
}
