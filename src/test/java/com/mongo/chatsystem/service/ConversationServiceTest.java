package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.conversation.AddMembersRequest;
import com.mongo.chatsystem.dto.request.conversation.ArchiveConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.ConversationCursor;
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
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSettingsResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.LeaveGroupResponse;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.conversation.MemberRemovedEventPayload;
import com.mongo.chatsystem.dto.response.conversation.MemberUpdatedEventPayload;
import com.mongo.chatsystem.dto.response.conversation.MessageReadEventPayload;
import com.mongo.chatsystem.dto.response.conversation.RemoveMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.UpdateMemberRoleResponse;
import com.mongo.chatsystem.entity.Conversation;
import com.mongo.chatsystem.entity.ConversationType;
import com.mongo.chatsystem.entity.LastMessage;
import com.mongo.chatsystem.entity.Message;
import com.mongo.chatsystem.entity.MessageType;
import com.mongo.chatsystem.entity.Participant;
import com.mongo.chatsystem.entity.ParticipantRole;
import com.mongo.chatsystem.entity.User;
import com.mongo.chatsystem.entity.UserConversationState;
import com.mongo.chatsystem.enums.AddMemberPolicy;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.mapper.MessageMapper;
import com.mongo.chatsystem.repository.ConversationRepository;
import com.mongo.chatsystem.repository.MessageRepository;
import com.mongo.chatsystem.repository.UserConversationStateRepository;
import com.mongo.chatsystem.repository.UserRepository;
import com.mongo.chatsystem.service.impl.ConversationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserConversationStateRepository userConversationStateRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ChatWebSocketService chatWebSocketService;

    @Mock
    private PresenceService presenceService;

    @Mock
    private MessageMapper messageMapper;

    @InjectMocks
    private ConversationServiceImpl conversationService;

    private User userA;
    private User userB;
    private User userC;

    @BeforeEach
    void setUp() {
        userA = User.builder()
                .id("user_A_id")
                .username("usera")
                .displayName("User A")
                .isActive(true)
                .build();

        userB = User.builder()
                .id("user_B_id")
                .username("userb")
                .displayName("User B")
                .isActive(true)
                .build();

        userC = User.builder()
                .id("user_C_id")
                .username("userc")
                .displayName("User C")
                .isActive(true)
                .build();
    }

    @Test
    @DisplayName("Create DIRECT conversation when none exists - Should create new and init states")
    void testCreateDirectConversation_Success() {
        CreateConversationRequest request = CreateConversationRequest.builder()
                .memberIds(List.of("user_B_id"))
                .build();

        String directKey = "user_A_id_user_B_id";

        Conversation savedConversation = Conversation.builder()
                .id("conv_123")
                .type(ConversationType.DIRECT)
                .directKey(directKey)
                .createdBy("user_A_id")
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(conversationRepository.findByDirectKey(directKey)).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class))).thenReturn(savedConversation);
        when(userRepository.findAllById(any())).thenReturn(List.of(userA, userB));

        ConversationResponse response = conversationService.createConversation("user_A_id", request);

        assertNotNull(response);
        assertEquals("conv_123", response.getId());
        assertEquals(ConversationType.DIRECT, response.getType());
        verify(conversationRepository).save(any(Conversation.class));
        verify(userConversationStateRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("Create DIRECT conversation when one already exists - Should return existing (Idempotency)")
    void testCreateDirectConversation_Idempotency() {
        CreateConversationRequest request = CreateConversationRequest.builder()
                .userId("user_B_id")
                .build();

        String directKey = "user_A_id_user_B_id";

        Conversation existingConversation = Conversation.builder()
                .id("conv_existing_123")
                .type(ConversationType.DIRECT)
                .directKey(directKey)
                .createdBy("user_B_id")
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(conversationRepository.findByDirectKey(directKey)).thenReturn(Optional.of(existingConversation));
        when(userRepository.findAllById(any())).thenReturn(List.of(userA, userB));

        ConversationResponse response = conversationService.createConversation("user_A_id", request);

        assertNotNull(response);
        assertEquals("conv_existing_123", response.getId());
    }

    @Test
    @DisplayName("Concurrent creation race condition - Recovers gracefully from DuplicateKeyException")
    void testCreateDirectConversation_RaceConditionRecovery() {
        CreateConversationRequest request = CreateConversationRequest.builder()
                .memberIds(List.of("user_B_id"))
                .build();

        String directKey = "user_A_id_user_B_id";

        Conversation concurrentSavedConv = Conversation.builder()
                .id("conv_won_race_123")
                .type(ConversationType.DIRECT)
                .directKey(directKey)
                .createdBy("user_A_id")
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(conversationRepository.findByDirectKey(directKey))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(concurrentSavedConv));
        when(conversationRepository.save(any(Conversation.class)))
                .thenThrow(new DuplicateKeyException("E11000 duplicate key error collection"));
        when(userRepository.findAllById(any())).thenReturn(List.of(userA, userB));

        ConversationResponse response = conversationService.createConversation("user_A_id", request);

        assertNotNull(response);
        assertEquals("conv_won_race_123", response.getId());
    }

    @Test
    @DisplayName("Create conversation with oneself - Should throw CANNOT_CHAT_WITH_YOURSELF")
    void testCreateConversation_SelfChat_ThrowsException() {
        CreateConversationRequest request = CreateConversationRequest.builder()
                .memberIds(List.of("user_A_id"))
                .build();

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.createConversation("user_A_id", request));

        assertEquals(ErrorCode.CANNOT_CHAT_WITH_YOURSELF, ex.getErrorCode());
    }

    @Test
    @DisplayName("GET /api/v1/conversations - Cursor Pagination with sorting and unreadCount calculation")
    void testGetConversations_CursorPagination_Success() {
        Instant now = Instant.now();

        UserConversationState state1 = UserConversationState.builder()
                .id("state_001")
                .userId("user_A_id")
                .conversationId("conv_001")
                .pinned(true)
                .muted(false)
                .archived(false)
                .lastReadSeq(145L)
                .myRole(ParticipantRole.MEMBER)
                .lastMessageAt(now)
                .build();

        UserConversationState state2 = UserConversationState.builder()
                .id("state_002")
                .userId("user_A_id")
                .conversationId("conv_002")
                .pinned(false)
                .muted(true)
                .archived(false)
                .lastReadSeq(100L)
                .myRole(ParticipantRole.OWNER)
                .lastMessageAt(now.minusSeconds(60))
                .build();

        Conversation conv1 = Conversation.builder()
                .id("conv_001")
                .type(ConversationType.DIRECT)
                .lastSeq(150L)
                .lastMessageAt(now)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .lastMessage(LastMessage.builder()
                        .messageId("msg_1")
                        .senderId("user_B_id")
                        .contentPreview("Hello Alice!")
                        .type(MessageType.TEXT)
                        .createdAt(now)
                        .build())
                .build();

        Conversation conv2 = Conversation.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .name("Backend Team")
                .avatar("https://example.com/group.png")
                .lastSeq(105L)
                .lastMessageAt(now.minusSeconds(60))
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        when(userConversationStateRepository.findStatesWithCursor(eq("user_A_id"), eq(false), any(), eq(21)))
                .thenReturn(List.of(state1, state2));
        when(conversationRepository.findAllById(List.of("conv_001", "conv_002")))
                .thenReturn(List.of(conv1, conv2));
        when(userRepository.findAllById(Set.of("user_B_id")))
                .thenReturn(List.of(userB));

        ConversationListResponse response = conversationService.getConversations("user_A_id", null, 20, false);

        assertNotNull(response);
        assertEquals(2, response.getItems().size());
        assertFalse(response.isHasNext());

        // Item 1: DIRECT, unreadCount = 150 - 145 = 5
        assertEquals("conv_001", response.getItems().get(0).getId());
        assertEquals("User B", response.getItems().get(0).getName());
        assertEquals(5L, response.getItems().get(0).getUnreadCount());
        assertTrue(response.getItems().get(0).isPinned());

        // Item 2: GROUP, unreadCount = 105 - 100 = 5
        assertEquals("conv_002", response.getItems().get(1).getId());
        assertEquals("Backend Team", response.getItems().get(1).getName());
        assertEquals(5L, response.getItems().get(1).getUnreadCount());
        assertFalse(response.getItems().get(1).isPinned());
    }

    @Test
    @DisplayName("GET /api/v1/conversations/{id} - DIRECT conversation returns otherUser profile")
    void testGetConversationDetail_Direct_ReturnsOtherUser() {
        Conversation conv = Conversation.builder()
                .id("conv_001")
                .type(ConversationType.DIRECT)
                .lastSeq(150L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .createdAt(Instant.now())
                .build();

        UserConversationState state = UserConversationState.builder()
                .userId("user_A_id")
                .conversationId("conv_001")
                .pinned(true)
                .muted(false)
                .lastReadSeq(145L)
                .build();

        when(conversationRepository.findById("conv_001")).thenReturn(Optional.of(conv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_001"))
                .thenReturn(Optional.of(state));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));

        ConversationDetailResponse detail = conversationService.getConversationDetail("user_A_id", "conv_001");

        assertNotNull(detail);
        assertEquals(ConversationType.DIRECT, detail.getType());
        assertNotNull(detail.getOtherUser());
        assertEquals("user_B_id", detail.getOtherUser().getId());
        assertEquals("User B", detail.getOtherUser().getDisplayName());
        assertNull(detail.getName()); // DIRECT không trả về name cấp ngoài
        assertEquals(2, detail.getMemberCount());
        assertEquals(145L, detail.getLastReadSeq());
        assertEquals(150L, detail.getLastSeq());
    }

    @Test
    @DisplayName("GET /api/v1/conversations/{id} - GROUP conversation returns group info")
    void testGetConversationDetail_Group_ReturnsGroupInfo() {
        Conversation conv = Conversation.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .name("Backend Team")
                .avatar("https://example.com/group.png")
                .description("Team Java Backend")
                .lastSeq(200L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_C_id").role(ParticipantRole.MEMBER).build()
                ))
                .createdAt(Instant.now())
                .build();

        UserConversationState state = UserConversationState.builder()
                .userId("user_A_id")
                .conversationId("conv_002")
                .pinned(false)
                .muted(false)
                .lastReadSeq(190L)
                .build();

        when(conversationRepository.findById("conv_002")).thenReturn(Optional.of(conv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_002"))
                .thenReturn(Optional.of(state));

        ConversationDetailResponse detail = conversationService.getConversationDetail("user_A_id", "conv_002");

        assertNotNull(detail);
        assertEquals(ConversationType.GROUP, detail.getType());
        assertEquals("Backend Team", detail.getName());
        assertEquals("Team Java Backend", detail.getDescription());
        assertNull(detail.getOtherUser());
        assertEquals(3, detail.getMemberCount());
        assertEquals(ParticipantRole.OWNER, detail.getMyRole());
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id} - Update GROUP conversation by OWNER creates SYSTEM message")
    void testUpdateGroupConversation_ByOwner_Success() {
        Conversation conv = Conversation.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .name("Old Team")
                .lastSeq(10L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .createdAt(Instant.now())
                .build();

        UpdateGroupConversationRequest request = UpdateGroupConversationRequest.builder()
                .name("Java Backend Team")
                .description("New Description")
                .build();

        Message savedSystemMsg = Message.builder()
                .id("sys_msg_1")
                .type(MessageType.SYSTEM)
                .content("Group name changed to 'Java Backend Team'. Group description updated.")
                .build();

        UserConversationState stateA = UserConversationState.builder()
                .userId("user_A_id").conversationId("conv_002").build();

        when(conversationRepository.findById("conv_002")).thenReturn(Optional.of(conv));
        when(messageRepository.save(any(Message.class))).thenReturn(savedSystemMsg);
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userConversationStateRepository.findByConversationId("conv_002")).thenReturn(List.of(stateA));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_002"))
                .thenReturn(Optional.of(stateA));

        ConversationDetailResponse response = conversationService.updateGroupConversation("user_A_id", "conv_002", request);

        assertNotNull(response);
        assertEquals("Java Backend Team", response.getName());
        assertEquals("New Description", response.getDescription());
        verify(messageRepository).save(any(Message.class));
        verify(userConversationStateRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id} - Updating DIRECT conversation throws DIRECT_CANNOT_BE_MODIFIED")
    void testUpdateGroupConversation_OnDirect_ThrowsException() {
        Conversation directConv = Conversation.builder()
                .id("conv_001")
                .type(ConversationType.DIRECT)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UpdateGroupConversationRequest request = UpdateGroupConversationRequest.builder()
                .name("New Name")
                .build();

        when(conversationRepository.findById("conv_001")).thenReturn(Optional.of(directConv));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.updateGroupConversation("user_A_id", "conv_001", request));

        assertEquals(ErrorCode.DIRECT_CANNOT_BE_MODIFIED, ex.getErrorCode());
    }

    @Test
    @DisplayName("PATCH /api/v1/conversations/{id} - MEMBER updating GROUP throws FORBIDDEN_OPERATION")
    void testUpdateGroupConversation_ByMember_ThrowsForbidden() {
        Conversation groupConv = Conversation.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .name("Old Team")
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UpdateGroupConversationRequest request = UpdateGroupConversationRequest.builder()
                .name("New Name")
                .build();

        when(conversationRepository.findById("conv_002")).thenReturn(Optional.of(groupConv));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.updateGroupConversation("user_B_id", "conv_002", request));

        assertEquals(ErrorCode.FORBIDDEN_OPERATION, ex.getErrorCode());
    }

    @Test
    @DisplayName("DELETE /api/v1/conversations/{id} - DIRECT: Hides conversation for current user only")
    void testDeleteOrHideConversation_Direct_HidesForMeOnly() {
        Conversation directConv = Conversation.builder()
                .id("conv_001")
                .type(ConversationType.DIRECT)
                .lastSeq(15L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UserConversationState stateA = UserConversationState.builder()
                .userId("user_A_id")
                .conversationId("conv_001")
                .hidden(false)
                .build();

        when(conversationRepository.findById("conv_001")).thenReturn(Optional.of(directConv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_001"))
                .thenReturn(Optional.of(stateA));

        DeleteConversationResponse response = conversationService.deleteOrHideConversation("user_A_id", "conv_001");

        assertNotNull(response);
        assertEquals("conv_001", response.getConversationId());
        assertEquals("HIDDEN", response.getAction());
        assertTrue(response.isHidden());
        assertFalse(response.isDeleted());
        assertTrue(stateA.isHidden());
        assertEquals(15L, stateA.getHiddenAtSeq());
        verify(userConversationStateRepository).save(stateA);
    }

    @Test
    @DisplayName("DELETE /api/v1/conversations/{id} - GROUP by OWNER: Soft deletes group and hides all members states")
    void testDeleteOrHideConversation_Group_ByOwner_DisbandsGroup() {
        Conversation groupConv = Conversation.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .lastSeq(20L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UserConversationState stateA = UserConversationState.builder()
                .userId("user_A_id").conversationId("conv_002").hidden(false).build();
        UserConversationState stateB = UserConversationState.builder()
                .userId("user_B_id").conversationId("conv_002").hidden(false).build();

        when(conversationRepository.findById("conv_002")).thenReturn(Optional.of(groupConv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_002"))
                .thenReturn(Optional.of(stateA));
        when(userConversationStateRepository.findByConversationId("conv_002"))
                .thenReturn(List.of(stateA, stateB));

        DeleteConversationResponse response = conversationService.deleteOrHideConversation("user_A_id", "conv_002");

        assertNotNull(response);
        assertEquals("conv_002", response.getConversationId());
        assertEquals("DISBANDED", response.getAction());
        assertTrue(response.isDeleted());
        assertTrue(response.isHidden());
        assertTrue(groupConv.isDeleted());
        assertEquals("user_A_id", groupConv.getDeletedBy());
        assertTrue(stateA.isHidden());
        assertTrue(stateB.isHidden());
        verify(conversationRepository).save(groupConv);
        verify(userConversationStateRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("DELETE /api/v1/conversations/{id} - GROUP by MEMBER: Hides conversation for member only")
    void testDeleteOrHideConversation_Group_ByMember_HidesForMemberOnly() {
        Conversation groupConv = Conversation.builder()
                .id("conv_002")
                .type(ConversationType.GROUP)
                .lastSeq(20L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UserConversationState stateB = UserConversationState.builder()
                .userId("user_B_id").conversationId("conv_002").hidden(false).build();

        when(conversationRepository.findById("conv_002")).thenReturn(Optional.of(groupConv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_B_id", "conv_002"))
                .thenReturn(Optional.of(stateB));

        DeleteConversationResponse response = conversationService.deleteOrHideConversation("user_B_id", "conv_002");

        assertNotNull(response);
        assertEquals("conv_002", response.getConversationId());
        assertEquals("HIDDEN", response.getAction());
        assertTrue(response.isHidden());
        assertFalse(response.isDeleted());
        assertFalse(groupConv.isDeleted());
        assertTrue(stateB.isHidden());
        verify(userConversationStateRepository).save(stateB);
    }

    @Test
    @DisplayName("addMembers - Success: OWNER adds new member userC")
    void testAddMembers_Success_OwnerAddsNewMember() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .addMemberPolicy(AddMemberPolicy.ADMIN_ONLY)
                .lastSeq(5L)
                .participants(new java.util.ArrayList<>(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                )))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_C_id"))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(List.of("user_C_id"))).thenReturn(List.of(userC));
        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_C_id", "conv_group_01"))
                .thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_01");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        AddMembersResponse response = conversationService.addMembers("user_A_id", "conv_group_01", request);

        assertNotNull(response);
        assertEquals(1, response.getAdded().size());
        assertEquals(0, response.getSkipped().size());
        assertEquals("user_C_id", response.getAdded().get(0).getUserId());
        assertEquals(3, response.getTotalMembers());
        verify(chatWebSocketService).sendMemberAddedEvent(eq(groupConv), any());
        verify(chatWebSocketService).sendNewMessageEvent(eq(groupConv), any());
    }

    @Test
    @DisplayName("addMembers - Forbidden: MEMBER attempts to add when policy is ADMIN_ONLY")
    void testAddMembers_Forbidden_WhenAdminOnlyAndMemberTriesToAdd() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .addMemberPolicy(AddMemberPolicy.ADMIN_ONLY)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_C_id"))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.addMembers("user_B_id", "conv_group_01", request)
        );
        assertEquals(ErrorCode.FORBIDDEN_OPERATION, ex.getErrorCode());
    }

    @Test
    @DisplayName("addMembers - Success: MEMBER adds member when policy is ALL_MEMBERS")
    void testAddMembers_Success_WhenAllMembersPolicy() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .addMemberPolicy(AddMemberPolicy.ALL_MEMBERS)
                .lastSeq(1L)
                .participants(new java.util.ArrayList<>(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                )))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_C_id"))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(List.of("user_C_id"))).thenReturn(List.of(userC));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_C_id", "conv_group_01"))
                .thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_02");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        AddMembersResponse response = conversationService.addMembers("user_B_id", "conv_group_01", request);

        assertNotNull(response);
        assertEquals(1, response.getAdded().size());
        assertEquals("user_C_id", response.getAdded().get(0).getUserId());
    }

    @Test
    @DisplayName("addMembers - 409 Conflict: Single user is already an active member")
    void testAddMembers_ThrowsAlreadyMember_WhenSingleUserAlreadyActive() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_B_id"))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.addMembers("user_A_id", "conv_group_01", request)
        );
        assertEquals(ErrorCode.ALREADY_MEMBER, ex.getErrorCode());
    }

    @Test
    @DisplayName("addMembers - Re-join: User previously left (leftAt != null) is re-added")
    void testAddMembers_RejoinsLeftMember() {
        Participant leftParticipant = Participant.builder()
                .userId("user_C_id")
                .role(ParticipantRole.MEMBER)
                .leftAt(Instant.now().minusSeconds(3600))
                .build();

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .addMemberPolicy(AddMemberPolicy.ADMIN_ONLY)
                .lastSeq(10L)
                .participants(new java.util.ArrayList<>(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        leftParticipant
                )))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_C_id"))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(List.of("user_C_id"))).thenReturn(List.of(userC));
        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_C_id", "conv_group_01"))
                .thenReturn(Optional.of(UserConversationState.builder().userId("user_C_id").conversationId("conv_group_01").hidden(true).build()));
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_03");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        AddMembersResponse response = conversationService.addMembers("user_A_id", "conv_group_01", request);

        assertNotNull(response);
        assertEquals(1, response.getAdded().size());
        assertNull(leftParticipant.getLeftAt(), "leftAt must be reset to null when re-added");
        assertEquals(2, response.getTotalMembers());
    }

    @Test
    @DisplayName("addMembers - Batch: Returns added and skipped members")
    void testAddMembers_Batch_ReturnsAddedAndSkipped() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .addMemberPolicy(AddMemberPolicy.ADMIN_ONLY)
                .lastSeq(2L)
                .participants(new java.util.ArrayList<>(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                )))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_B_id", "user_C_id"))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(List.of("user_C_id"))).thenReturn(List.of(userC));
        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_C_id", "conv_group_01"))
                .thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_04");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        AddMembersResponse response = conversationService.addMembers("user_A_id", "conv_group_01", request);

        assertNotNull(response);
        assertEquals(1, response.getAdded().size());
        assertEquals("user_C_id", response.getAdded().get(0).getUserId());
        assertEquals(1, response.getSkipped().size());
        assertEquals("user_B_id", response.getSkipped().get(0).getUserId());
        assertEquals("ALREADY_MEMBER", response.getSkipped().get(0).getReason());
        assertEquals(3, response.getTotalMembers());
    }

    @Test
    @DisplayName("addMembers - Error: Operation rejected on DIRECT conversation")
    void testAddMembers_ThrowsNotAGroup_WhenDirect() {
        Conversation directConv = Conversation.builder()
                .id("conv_direct_01")
                .type(ConversationType.DIRECT)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_C_id"))
                .build();

        when(conversationRepository.findById("conv_direct_01")).thenReturn(Optional.of(directConv));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.addMembers("user_A_id", "conv_direct_01", request)
        );
        assertEquals(ErrorCode.NOT_A_GROUP, ex.getErrorCode());
    }

    @Test
    @DisplayName("addMembers - Error: Throws MEMBER_LIMIT_EXCEEDED when exceeding max group members")
    void testAddMembers_ThrowsMemberLimitExceeded() {
        List<Participant> maxParticipants = new java.util.ArrayList<>();
        maxParticipants.add(Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build());
        for (int i = 1; i < ConversationServiceImpl.MAX_GROUP_MEMBERS; i++) {
            maxParticipants.add(Participant.builder().userId("u_" + i).role(ParticipantRole.MEMBER).build());
        }

        Conversation groupConv = Conversation.builder()
                .id("conv_group_full")
                .type(ConversationType.GROUP)
                .addMemberPolicy(AddMemberPolicy.ADMIN_ONLY)
                .participants(maxParticipants)
                .build();

        AddMembersRequest request = AddMembersRequest.builder()
                .userIds(List.of("user_C_id"))
                .build();

        when(conversationRepository.findById("conv_group_full")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(List.of("user_C_id"))).thenReturn(List.of(userC));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.addMembers("user_A_id", "conv_group_full", request)
        );
        assertEquals(ErrorCode.MEMBER_LIMIT_EXCEEDED, ex.getErrorCode());
    }

    @Test
    @DisplayName("getConversationMembers - Sorted OWNER -> ADMIN -> MEMBER then joinedAt, excludes leftAt != null, includes Presence")
    void testGetConversationMembers_SortedAndWithPresence() {
        Instant t1 = Instant.parse("2026-11-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-11-01T10:05:00Z");
        Instant t3 = Instant.parse("2026-11-01T10:10:00Z");

        User userD = User.builder().id("user_D_id").username("userd").displayName("User D").isActive(true).build();

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_C_id").role(ParticipantRole.MEMBER).joinedAt(t1).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.ADMIN).joinedAt(t2).build(),
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).joinedAt(t3).build(),
                        Participant.builder().userId("user_D_id").role(ParticipantRole.MEMBER).joinedAt(t1).leftAt(t2).build()
                ))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(Set.of("user_A_id", "user_B_id", "user_C_id")))
                .thenReturn(List.of(userA, userB, userC));
        when(presenceService.getOnlineStatuses(Set.of("user_A_id", "user_B_id", "user_C_id")))
                .thenReturn(java.util.Map.of("user_A_id", true, "user_B_id", false, "user_C_id", true));

        ConversationMemberListResponse response =
                conversationService.getConversationMembers("user_C_id", "conv_group_01", null, 20, null);

        assertNotNull(response);
        assertEquals(3, response.getTotalCount());
        assertFalse(response.isHasNext());
        assertNull(response.getNextCursor());
        assertEquals(3, response.getItems().size());

        // Sort order: OWNER (user_A_id) -> ADMIN (user_B_id) -> MEMBER (user_C_id)
        assertEquals("user_A_id", response.getItems().get(0).getUserId());
        assertEquals(ParticipantRole.OWNER, response.getItems().get(0).getRole());
        assertTrue(response.getItems().get(0).isOnline());

        assertEquals("user_B_id", response.getItems().get(1).getUserId());
        assertEquals(ParticipantRole.ADMIN, response.getItems().get(1).getRole());
        assertFalse(response.getItems().get(1).isOnline());

        assertEquals("user_C_id", response.getItems().get(2).getUserId());
        assertEquals(ParticipantRole.MEMBER, response.getItems().get(2).getRole());
        assertTrue(response.getItems().get(2).isOnline());

        // Ensure single batch userRepository.findAllById call (no N+1)
        verify(userRepository).findAllById(Set.of("user_A_id", "user_B_id", "user_C_id"));
    }

    @Test
    @DisplayName("getConversationMembers - Cursor pagination works across pages")
    void testGetConversationMembers_CursorPagination() {
        Instant t1 = Instant.parse("2026-11-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-11-01T10:05:00Z");
        Instant t3 = Instant.parse("2026-11-01T10:10:00Z");

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).joinedAt(t1).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).joinedAt(t2).build(),
                        Participant.builder().userId("user_C_id").role(ParticipantRole.MEMBER).joinedAt(t3).build()
                ))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(Set.of("user_A_id", "user_B_id")))
                .thenReturn(List.of(userA, userB));
        when(userRepository.findAllById(Set.of("user_C_id")))
                .thenReturn(List.of(userC));

        ConversationMemberListResponse page1 =
                conversationService.getConversationMembers("user_A_id", "conv_group_01", null, 2, null);

        assertEquals(2, page1.getItems().size());
        assertTrue(page1.isHasNext());
        assertNotNull(page1.getNextCursor());
        assertEquals(3, page1.getTotalCount());
        assertEquals("user_A_id", page1.getItems().get(0).getUserId());
        assertEquals("user_B_id", page1.getItems().get(1).getUserId());

        ConversationMemberListResponse page2 =
                conversationService.getConversationMembers("user_A_id", "conv_group_01", page1.getNextCursor(), 2, null);

        assertEquals(1, page2.getItems().size());
        assertFalse(page2.isHasNext());
        assertNull(page2.getNextCursor());
        assertEquals("user_C_id", page2.getItems().get(0).getUserId());
    }

    @Test
    @DisplayName("getConversationMembers - Search query filters by displayName or username")
    void testGetConversationMembers_SearchQuery() {
        Instant t1 = Instant.parse("2026-11-01T10:00:00Z");
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).joinedAt(t1).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).joinedAt(t1).build(),
                        Participant.builder().userId("user_C_id").role(ParticipantRole.MEMBER).joinedAt(t1).build()
                ))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findAllById(Set.of("user_A_id", "user_B_id", "user_C_id")))
                .thenReturn(List.of(userA, userB, userC));

        ConversationMemberListResponse res =
                conversationService.getConversationMembers("user_A_id", "conv_group_01", null, 20, "User B");

        assertEquals(1, res.getItems().size());
        assertEquals("user_B_id", res.getItems().get(0).getUserId());
        assertEquals(1, res.getTotalCount());
    }

    @Test
    @DisplayName("getConversationMembers - Unauthorized: Non-member or left member cannot view members")
    void testGetConversationMembers_Unauthorized() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).leftAt(Instant.now()).build()
                ))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));

        AppException exOutside = assertThrows(AppException.class, () ->
                conversationService.getConversationMembers("user_C_id", "conv_group_01", null, 20, null)
        );
        assertEquals(ErrorCode.UNAUTHORIZED, exOutside.getErrorCode());

        AppException exLeft = assertThrows(AppException.class, () ->
                conversationService.getConversationMembers("user_B_id", "conv_group_01", null, 20, null)
        );
        assertEquals(ErrorCode.UNAUTHORIZED, exLeft.getErrorCode());
    }

    @Test
    @DisplayName("getConversationMembers - Invalid cursor throws INVALID_CURSOR")
    void testGetConversationMembers_InvalidCursor() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build()
                ))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.getConversationMembers("user_A_id", "conv_group_01", "invalid_cursor", 20, null)
        );
        assertEquals(ErrorCode.INVALID_CURSOR, ex.getErrorCode());
    }

    @Test
    @DisplayName("removeMember - OWNER removes ADMIN successfully and emits member.removed + system message")
    void testRemoveMember_OwnerRemovesAdmin_Success() {
        Participant owner = Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build();
        Participant admin = Participant.builder().userId("user_B_id").role(ParticipantRole.ADMIN).build();
        Participant member = Participant.builder().userId("user_C_id").role(ParticipantRole.MEMBER).build();

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .lastSeq(5L)
                .participants(new java.util.ArrayList<>(List.of(owner, admin, member)))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_rm");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        RemoveMemberResponse response = conversationService.removeMember("user_A_id", "conv_group_01", "user_B_id");

        assertEquals("conv_group_01", response.getConversationId());
        assertEquals("user_B_id", response.getRemovedUserId());
        assertEquals(2, response.getTotalMembers());
        assertNotNull(admin.getLeftAt());
        verify(chatWebSocketService).sendMemberRemovedEvent(eq(groupConv), eq("user_B_id"), any(MemberRemovedEventPayload.class));
        verify(chatWebSocketService).sendNewMessageEvent(eq(groupConv), any());
    }

    @Test
    @DisplayName("removeMember - ADMIN cannot remove another ADMIN or OWNER, self-remove throws 400")
    void testRemoveMember_PermissionsAndSelfRemove() {
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.ADMIN).build(),
                        Participant.builder().userId("user_C_id").role(ParticipantRole.ADMIN).build()
                ))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));

        AppException selfEx = assertThrows(AppException.class, () ->
                conversationService.removeMember("user_B_id", "conv_group_01", "user_B_id")
        );
        assertEquals(ErrorCode.CANNOT_REMOVE_SELF, selfEx.getErrorCode());

        AppException adminRemoveAdminEx = assertThrows(AppException.class, () ->
                conversationService.removeMember("user_B_id", "conv_group_01", "user_C_id")
        );
        assertEquals(ErrorCode.FORBIDDEN_OPERATION, adminRemoveAdminEx.getErrorCode());

        AppException adminRemoveOwnerEx = assertThrows(AppException.class, () ->
                conversationService.removeMember("user_B_id", "conv_group_01", "user_A_id")
        );
        assertEquals(ErrorCode.FORBIDDEN_OPERATION, adminRemoveOwnerEx.getErrorCode());
    }

    @Test
    @DisplayName("updateMemberRole - OWNER transfers ownership atomically (old OWNER -> ADMIN)")
    void testUpdateMemberRole_OwnerTransfersOwnership() {
        Participant owner = Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build();
        Participant target = Participant.builder().userId("user_B_id").role(ParticipantRole.ADMIN).build();

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .lastSeq(3L)
                .participants(new java.util.ArrayList<>(List.of(owner, target)))
                .build();

        UserConversationState ownerState = UserConversationState.builder().userId("user_A_id").conversationId("conv_group_01").myRole(ParticipantRole.OWNER).build();
        UserConversationState targetState = UserConversationState.builder().userId("user_B_id").conversationId("conv_group_01").myRole(ParticipantRole.ADMIN).build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_group_01")).thenReturn(Optional.of(ownerState));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_B_id", "conv_group_01")).thenReturn(Optional.of(targetState));
        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_role");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        UpdateMemberRoleResponse response = conversationService.updateMemberRole(
                "user_A_id",
                "conv_group_01",
                "user_B_id",
                UpdateMemberRoleRequest.builder().role(ParticipantRole.OWNER).build()
        );

        assertEquals(ParticipantRole.OWNER, response.getRole());
        assertEquals("user_A_id", response.getPreviousOwnerId());
        assertEquals(ParticipantRole.ADMIN, response.getPreviousOwnerRole());
        assertEquals(ParticipantRole.OWNER, target.getRole());
        assertEquals(ParticipantRole.ADMIN, owner.getRole());
        assertEquals(ParticipantRole.ADMIN, ownerState.getMyRole());
        assertEquals(ParticipantRole.OWNER, targetState.getMyRole());
        verify(chatWebSocketService).sendMemberUpdatedEvent(eq(groupConv), any(MemberUpdatedEventPayload.class));
    }

    @Test
    @DisplayName("updateMemberRole - ADMIN can promote MEMBER -> ADMIN, cannot demote or transfer OWNER, cannot change own role")
    void testUpdateMemberRole_AdminPermissionsAndSelfCheck() {
        Participant owner = Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build();
        Participant admin = Participant.builder().userId("user_B_id").role(ParticipantRole.ADMIN).build();
        Participant member = Participant.builder().userId("user_C_id").role(ParticipantRole.MEMBER).build();

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .lastSeq(3L)
                .participants(new java.util.ArrayList<>(List.of(owner, admin, member)))
                .build();

        UserConversationState memberState = UserConversationState.builder().userId("user_C_id").conversationId("conv_group_01").myRole(ParticipantRole.MEMBER).build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_C_id", "conv_group_01")).thenReturn(Optional.of(memberState));
        when(userRepository.findById("user_B_id")).thenReturn(Optional.of(userB));
        when(userRepository.findById("user_C_id")).thenReturn(Optional.of(userC));
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_role2");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        AppException selfEx = assertThrows(AppException.class, () ->
                conversationService.updateMemberRole("user_B_id", "conv_group_01", "user_B_id",
                        UpdateMemberRoleRequest.builder().role(ParticipantRole.MEMBER).build())
        );
        assertEquals(ErrorCode.CANNOT_CHANGE_OWN_ROLE, selfEx.getErrorCode());

        AppException promoteToOwnerEx = assertThrows(AppException.class, () ->
                conversationService.updateMemberRole("user_B_id", "conv_group_01", "user_C_id",
                        UpdateMemberRoleRequest.builder().role(ParticipantRole.OWNER).build())
        );
        assertEquals(ErrorCode.FORBIDDEN_OPERATION, promoteToOwnerEx.getErrorCode());

        UpdateMemberRoleResponse ok = conversationService.updateMemberRole("user_B_id", "conv_group_01", "user_C_id",
                UpdateMemberRoleRequest.builder().role(ParticipantRole.ADMIN).build());
        assertEquals(ParticipantRole.ADMIN, ok.getRole());
        assertEquals(ParticipantRole.ADMIN, member.getRole());
    }

    @Test
    @DisplayName("leaveGroup - OWNER auto-transfers to earliest ADMIN before earliest MEMBER")
    void testLeaveGroup_OwnerAutoSelectsEarliestAdmin() {
        Instant t1 = Instant.parse("2026-11-01T08:00:00Z");
        Instant t2 = Instant.parse("2026-11-01T09:00:00Z");
        Instant t3 = Instant.parse("2026-11-01T10:00:00Z");

        Participant owner = Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).joinedAt(t1).build();
        Participant earliestMember = Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).joinedAt(t1).build();
        Participant admin = Participant.builder().userId("user_C_id").role(ParticipantRole.ADMIN).joinedAt(t2).build();

        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .lastSeq(4L)
                .participants(new java.util.ArrayList<>(List.of(owner, earliestMember, admin)))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(userConversationStateRepository.findByUserIdAndConversationId(any(), eq("conv_group_01")))
                .thenReturn(Optional.empty());
        when(userConversationStateRepository.save(any(UserConversationState.class))).thenAnswer(i -> i.getArgument(0));
        when(userRepository.findById("user_A_id")).thenReturn(Optional.of(userA));
        when(userRepository.findById("user_C_id")).thenReturn(Optional.of(userC));
        when(messageRepository.save(any(Message.class))).thenAnswer(i -> {
            Message m = i.getArgument(0);
            m.setId("msg_sys_leave");
            return m;
        });
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        LeaveGroupResponse response = conversationService.leaveGroup("user_A_id", "conv_group_01", null);

        assertTrue(response.isLeft());
        assertFalse(response.isGroupDeleted());
        assertEquals("user_C_id", response.getNewOwnerId());
        assertEquals(ParticipantRole.OWNER, admin.getRole());
        assertNotNull(owner.getLeftAt());
        assertEquals(2, response.getRemainingMembers());
        verify(chatWebSocketService).sendMemberRemovedEvent(eq(groupConv), eq("user_A_id"), any(MemberRemovedEventPayload.class));
        verify(chatWebSocketService).sendMemberUpdatedEvent(eq(groupConv), any(MemberUpdatedEventPayload.class));
    }

    @Test
    @DisplayName("leaveGroup - Last member soft-deletes the group")
    void testLeaveGroup_LastMemberSoftDeletesGroup() {
        Participant owner = Participant.builder().userId("user_A_id").role(ParticipantRole.OWNER).build();
        Conversation groupConv = Conversation.builder()
                .id("conv_group_01")
                .type(ConversationType.GROUP)
                .lastSeq(1L)
                .participants(new java.util.ArrayList<>(List.of(owner)))
                .build();

        when(conversationRepository.findById("conv_group_01")).thenReturn(Optional.of(groupConv));
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(i -> i.getArgument(0));

        LeaveGroupResponse response = conversationService.leaveGroup("user_A_id", "conv_group_01", null);

        assertTrue(response.isLeft());
        assertTrue(response.isGroupDeleted());
        assertEquals(0, response.getRemainingMembers());
        assertTrue(groupConv.isDeleted());
        assertNotNull(groupConv.getDeletedAt());
        verify(chatWebSocketService).sendMemberRemovedEvent(eq(groupConv), eq("user_A_id"), any(MemberRemovedEventPayload.class));
    }

    @Test
    @DisplayName("markAsRead - Monotonic lastReadSeq never goes backward and emits message.read")
    void testMarkAsRead_MonotonicAndBroadcast() {
        Conversation conv = Conversation.builder()
                .id("conv_01")
                .type(ConversationType.DIRECT)
                .lastSeq(10L)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UserConversationState state = UserConversationState.builder()
                .userId("user_A_id")
                .conversationId("conv_01")
                .lastReadSeq(6L)
                .build();

        when(conversationRepository.findById("conv_01")).thenReturn(Optional.of(conv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_01"))
                .thenReturn(Optional.of(state));
        when(userConversationStateRepository.save(any(UserConversationState.class))).thenAnswer(i -> i.getArgument(0));

        // Calling with older seq (4) should NOT move lastReadSeq backward from 6
        MarkReadResponse olderRes = conversationService.markAsRead("user_A_id", "conv_01", new MarkReadRequest(4L));
        assertEquals(6L, olderRes.getLastReadSeq());
        assertEquals(4L, olderRes.getUnreadCount());

        // Calling with null defaults to lastSeq = 10 -> unreadCount = 0
        MarkReadResponse fullRes = conversationService.markAsRead("user_A_id", "conv_01", null);
        assertEquals(10L, fullRes.getLastReadSeq());
        assertEquals(0L, fullRes.getUnreadCount());
        verify(chatWebSocketService, org.mockito.Mockito.times(2))
                .sendConversationEvent(eq(conv), any(MessageReadEventPayload.class));
    }

    @Test
    @DisplayName("pinConversation - Throws 422 PIN_LIMIT when exceeding 5 pinned conversations")
    void testPinConversation_ExceedsLimitThrows422() {
        Conversation conv = Conversation.builder()
                .id("conv_06")
                .type(ConversationType.DIRECT)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UserConversationState state = UserConversationState.builder()
                .userId("user_A_id")
                .conversationId("conv_06")
                .pinned(false)
                .build();

        when(conversationRepository.findById("conv_06")).thenReturn(Optional.of(conv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_06"))
                .thenReturn(Optional.of(state));
        when(userConversationStateRepository.countByUserIdAndPinnedTrueAndHiddenFalse("user_A_id")).thenReturn(5L);

        AppException ex = assertThrows(AppException.class, () ->
                conversationService.pinConversation("user_A_id", "conv_06", new PinConversationRequest(true))
        );
        assertEquals(ErrorCode.PIN_LIMIT, ex.getErrorCode());
    }

    @Test
    @DisplayName("muteConversation & archiveConversation - Update personal flags idempotently")
    void testMuteAndArchiveConversation() {
        Conversation conv = Conversation.builder()
                .id("conv_01")
                .type(ConversationType.DIRECT)
                .participants(List.of(
                        Participant.builder().userId("user_A_id").role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId("user_B_id").role(ParticipantRole.MEMBER).build()
                ))
                .build();

        UserConversationState state = UserConversationState.builder()
                .userId("user_A_id")
                .conversationId("conv_01")
                .build();

        Instant future = Instant.now().plusSeconds(3600);
        when(conversationRepository.findById("conv_01")).thenReturn(Optional.of(conv));
        when(userConversationStateRepository.findByUserIdAndConversationId("user_A_id", "conv_01"))
                .thenReturn(Optional.of(state));
        when(userConversationStateRepository.save(any(UserConversationState.class))).thenAnswer(i -> i.getArgument(0));

        ConversationSettingsResponse mutedRes = conversationService.muteConversation(
                "user_A_id", "conv_01", new MuteConversationRequest(true, future));
        assertTrue(mutedRes.isMuted());
        assertEquals(future, mutedRes.getMutedUntil());

        ConversationSettingsResponse archivedRes = conversationService.archiveConversation(
                "user_A_id", "conv_01", new ArchiveConversationRequest(true));
        assertTrue(archivedRes.isArchived());
    }
}
