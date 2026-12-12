package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.configuration.UserPrincipal;
import com.mongo.chatsystem.dto.request.conversation.AddMembersRequest;
import com.mongo.chatsystem.dto.request.conversation.ArchiveConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.CreateConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.LeaveGroupRequest;
import com.mongo.chatsystem.dto.request.conversation.MarkReadRequest;
import com.mongo.chatsystem.dto.request.conversation.MuteConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.PinConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateGroupConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateMemberRoleRequest;
import com.mongo.chatsystem.dto.response.conversation.AddMembersResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationDetailResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationMemberListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSettingsResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSummaryResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.LeaveGroupResponse;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.conversation.OtherUserResponse;
import com.mongo.chatsystem.dto.response.conversation.ParticipantResponse;
import com.mongo.chatsystem.dto.response.conversation.RemoveMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.UpdateMemberRoleResponse;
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

    @Test
    @DisplayName("GET /api/v1/conversations/{id}/members - Get paginated members list")
    void testGetConversationMembersSuccess() throws Exception {
        ConversationMemberListResponse response = ConversationMemberListResponse.builder()
                .items(List.of(
                        ConversationMemberResponse.builder()
                                .userId("user_A_id")
                                .username("usera")
                                .displayName("User A")
                                .role(ParticipantRole.OWNER)
                                .online(true)
                                .build(),
                        ConversationMemberResponse.builder()
                                .userId("user_B_id")
                                .username("userb")
                                .displayName("User B")
                                .role(ParticipantRole.MEMBER)
                                .online(false)
                                .build()
                ))
                .nextCursor("next_cursor_token")
                .hasNext(true)
                .totalCount(5)
                .build();

        when(conversationService.getConversationMembers("user_A_id", "conv_group_01", null, 20, null))
                .thenReturn(response);

        mockMvc.perform(get("/api/v1/conversations/conv_group_01/members"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.items.length()").value(2))
                .andExpect(jsonPath("$.result.items[0].role").value("OWNER"))
                .andExpect(jsonPath("$.result.items[0].online").value(true))
                .andExpect(jsonPath("$.result.hasNext").value(true))
                .andExpect(jsonPath("$.result.nextCursor").value("next_cursor_token"))
                .andExpect(jsonPath("$.result.totalCount").value(5));
    }

    @Test
    @DisplayName("GET /api/v1/conversations/{id}/members - Forward cursor, limit and query params")
    void testGetConversationMembersWithParams() throws Exception {
        ConversationMemberListResponse response = ConversationMemberListResponse.builder()
                .items(Collections.emptyList())
                .nextCursor(null)
                .hasNext(false)
                .totalCount(0)
                .build();

        when(conversationService.getConversationMembers("user_A_id", "conv_group_01", "cur_1", 10, "alice"))
                .thenReturn(response);

        mockMvc.perform(get("/api/v1/conversations/conv_group_01/members")
                        .param("cursor", "cur_1")
                        .param("limit", "10")
                        .param("q", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.hasNext").value(false));
    }

    @Test
    @DisplayName("DELETE /api/v1/conversations/{id}/members/{userId} - Remove member")
    void testRemoveMemberEndpoint() throws Exception {
        RemoveMemberResponse response = RemoveMemberResponse.builder()
                .conversationId("conv_group_01")
                .removedUserId("user_B_id")
                .totalMembers(2)
                .build();

        when(conversationService.removeMember("user_A_id", "conv_group_01", "user_B_id"))
                .thenReturn(response);

        mockMvc.perform(delete("/api/v1/conversations/conv_group_01/members/user_B_id"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.removedUserId").value("user_B_id"));
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id}/members/{userId}/role - Update role")
    void testUpdateMemberRoleEndpoint() throws Exception {
        UpdateMemberRoleResponse response = UpdateMemberRoleResponse.builder()
                .conversationId("conv_group_01")
                .userId("user_B_id")
                .role(ParticipantRole.ADMIN)
                .build();

        when(conversationService.updateMemberRole(eq("user_A_id"), eq("conv_group_01"), eq("user_B_id"), any(UpdateMemberRoleRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/api/v1/conversations/conv_group_01/members/user_B_id/role")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.role").value("ADMIN"));
    }

    @Test
    @DisplayName("POST /api/v1/conversations/{id}/leave - Leave group")
    void testLeaveGroupEndpoint() throws Exception {
        LeaveGroupResponse response = LeaveGroupResponse.builder()
                .conversationId("conv_group_01")
                .left(true)
                .groupDeleted(false)
                .newOwnerId("user_B_id")
                .remainingMembers(2)
                .build();

        when(conversationService.leaveGroup(eq("user_A_id"), eq("conv_group_01"), any(LeaveGroupRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/conversations/conv_group_01/leave")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newOwnerId\": \"user_B_id\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.left").value(true))
                .andExpect(jsonPath("$.result.newOwnerId").value("user_B_id"));
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id}/read - Mark read")
    void testMarkAsReadEndpoint() throws Exception {
        MarkReadResponse response = MarkReadResponse.builder()
                .conversationId("conv_01")
                .lastReadSeq(15L)
                .unreadCount(0L)
                .build();

        when(conversationService.markAsRead(eq("user_A_id"), eq("conv_01"), any(MarkReadRequest.class)))
                .thenReturn(response);

        mockMvc.perform(patch("/api/v1/conversations/conv_01/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"upToSeq\": 15}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.lastReadSeq").value(15))
                .andExpect(jsonPath("$.result.unreadCount").value(0));
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id}/mute, pin, archive - Settings endpoints")
    void testSettingsEndpoints() throws Exception {
        when(conversationService.muteConversation(eq("user_A_id"), eq("conv_01"), any(MuteConversationRequest.class)))
                .thenReturn(ConversationSettingsResponse.builder().muted(true).build());
        when(conversationService.pinConversation(eq("user_A_id"), eq("conv_01"), any(PinConversationRequest.class)))
                .thenReturn(ConversationSettingsResponse.builder().pinned(true).build());
        when(conversationService.archiveConversation(eq("user_A_id"), eq("conv_01"), any(ArchiveConversationRequest.class)))
                .thenReturn(ConversationSettingsResponse.builder().archived(true).build());

        mockMvc.perform(patch("/api/v1/conversations/conv_01/mute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"muted\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.muted").value(true));

        mockMvc.perform(patch("/api/v1/conversations/conv_01/pin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.pinned").value(true));

        mockMvc.perform(patch("/api/v1/conversations/conv_01/archive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"archived\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.archived").value(true));
    }
}
