package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.conversation.ConversationCursor;
import com.mongo.chatsystem.dto.request.conversation.CreateConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateGroupConversationRequest;
import com.mongo.chatsystem.dto.response.conversation.ConversationDetailResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;
import com.mongo.chatsystem.entity.Conversation;
import com.mongo.chatsystem.entity.ConversationType;
import com.mongo.chatsystem.entity.LastMessage;
import com.mongo.chatsystem.entity.Message;
import com.mongo.chatsystem.entity.MessageType;
import com.mongo.chatsystem.entity.Participant;
import com.mongo.chatsystem.entity.ParticipantRole;
import com.mongo.chatsystem.entity.User;
import com.mongo.chatsystem.entity.UserConversationState;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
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
}
