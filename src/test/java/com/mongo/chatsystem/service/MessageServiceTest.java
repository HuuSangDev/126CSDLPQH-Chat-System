package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.message.ForwardMessageRequest;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.ToggleReactionRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResponse;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.dto.response.message.ReactionUpdatedEventPayload;
import com.mongo.chatsystem.entity.*;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.mapper.MessageMapper;
import com.mongo.chatsystem.repository.ConversationRepository;
import com.mongo.chatsystem.repository.MessageRepository;
import com.mongo.chatsystem.repository.UserConversationStateRepository;
import com.mongo.chatsystem.service.impl.MessageServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserConversationStateRepository userConversationStateRepository;

    @Mock
    private MessageMapper messageMapper;

    @Mock
    private ChatWebSocketService chatWebSocketService;

    @InjectMocks
    private MessageServiceImpl messageService;

    private static final String USER_A = "user_A_id";
    private static final String USER_B = "user_B_id";
    private static final String CONV_ID = "conv_123";
    private static final String MSG_ID = "msg_456";

    private Conversation sampleConversation;
    private Message sampleMessage;
    private MessageResponse sampleMessageResponse;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(messageService, "editWindowMinutes", 15L);
        ReflectionTestUtils.setField(messageService, "recallWindowMinutes", 60L);

        sampleConversation = Conversation.builder()
                .id(CONV_ID)
                .type(ConversationType.DIRECT)
                .participants(List.of(
                        Participant.builder().userId(USER_A).role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId(USER_B).role(ParticipantRole.MEMBER).build()
                ))
                .lastSeq(5L)
                .deleted(false)
                .createdAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .updatedAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .build();

        sampleMessage = Message.builder()
                .id(MSG_ID)
                .conversationId(CONV_ID)
                .senderId(USER_A)
                .clientMsgId("cmsg_111")
                .seq(5L)
                .type(MessageType.TEXT)
                .content("Xin chao")
                .edited(false)
                .deleted(false)
                .deletedFor(new ArrayList<>())
                .createdAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                .updatedAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                .build();

        sampleMessageResponse = new MessageResponse(
                MSG_ID,
                CONV_ID,
                USER_A,
                "cmsg_111",
                5L,
                MessageType.TEXT,
                "Xin chao",
                null,
                false,
                false,
                sampleMessage.getCreatedAt(),
                sampleMessage.getUpdatedAt()
        );
    }

    // ==========================================
    // 1. Tests for sendMessage
    // ==========================================

    @Test
    @DisplayName("Send message - Success")
    void testSendMessage_Success() {
        SendMessageRequest request = new SendMessageRequest(
                "cmsg_unique_123",
                MessageType.TEXT,
                "Hello world",
                null
        );

        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByConversationIdAndClientMsgId(CONV_ID, "cmsg_unique_123")).thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(messageMapper.toMessageResponse(any(Message.class))).thenReturn(sampleMessageResponse);
        when(userConversationStateRepository.findByConversationId(CONV_ID)).thenReturn(List.of(
                UserConversationState.builder().userId(USER_A).conversationId(CONV_ID).build(),
                UserConversationState.builder().userId(USER_B).conversationId(CONV_ID).build()
        ));

        MessageResponse result = messageService.sendMessage(USER_A, CONV_ID, request);

        assertNotNull(result);
        assertEquals(MSG_ID, result.id());
        assertEquals(6L, sampleConversation.getLastSeq());
        verify(conversationRepository).save(sampleConversation);
        verify(messageRepository).save(any(Message.class));
        verify(chatWebSocketService).sendNewMessageEvent(eq(sampleConversation), any(MessageResponse.class));
    }

    @Test
    @DisplayName("Send message - Idempotency returns existing message")
    void testSendMessage_Idempotency() {
        SendMessageRequest request = new SendMessageRequest(
                "cmsg_111",
                MessageType.TEXT,
                "Xin chao",
                null
        );

        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByConversationIdAndClientMsgId(CONV_ID, "cmsg_111")).thenReturn(Optional.of(sampleMessage));
        when(messageMapper.toMessageResponse(sampleMessage)).thenReturn(sampleMessageResponse);

        MessageResponse result = messageService.sendMessage(USER_A, CONV_ID, request);

        assertNotNull(result);
        assertEquals(MSG_ID, result.id());
        verify(messageRepository, never()).save(any(Message.class));
        verify(chatWebSocketService, never()).sendNewMessageEvent(any(), any());
    }

    @Test
    @DisplayName("Send message - Conversation not found")
    void testSendMessage_ConversationNotFound() {
        SendMessageRequest request = new SendMessageRequest("cmsg_111", MessageType.TEXT, "Hi", null);
        when(conversationRepository.findById("invalid_id")).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                messageService.sendMessage(USER_A, "invalid_id", request)
        );
        assertEquals(ErrorCode.CONVERSATION_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("Send message - User not a participant throws UNAUTHORIZED")
    void testSendMessage_UserNotParticipant() {
        SendMessageRequest request = new SendMessageRequest("cmsg_111", MessageType.TEXT, "Hi", null);
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.sendMessage("intruder_user_id", CONV_ID, request)
        );
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    // ==========================================
    // 2. Tests for getMessages
    // ==========================================

    @Test
    @DisplayName("Get messages - First page without cursor")
    void testGetMessages_FirstPage() {
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByConversationIdOrderBySeqDesc(eq(CONV_ID), any(PageRequest.class)))
                .thenReturn(List.of(sampleMessage));
        when(messageMapper.toMessageResponse(sampleMessage)).thenReturn(sampleMessageResponse);

        MessageListResponse response = messageService.getMessages(USER_A, CONV_ID, null, 20);

        assertNotNull(response);
        assertEquals(1, response.items().size());
        assertFalse(response.hasNext());
        assertNull(response.nextCursor());
    }

    @Test
    @DisplayName("Get messages - Filter out messages hidden for user (scope=me)")
    void testGetMessages_FilterDeletedForMe() {
        sampleMessage.getDeletedFor().add(USER_A);

        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByConversationIdOrderBySeqDesc(eq(CONV_ID), any(PageRequest.class)))
                .thenReturn(List.of(sampleMessage));

        MessageListResponse response = messageService.getMessages(USER_A, CONV_ID, null, 20);

        assertNotNull(response);
        assertEquals(0, response.items().size());
    }

    @Test
    @DisplayName("Get messages - With valid cursor and has next page")
    void testGetMessages_WithCursor_HasNext() {
        Message msg1 = Message.builder().id("m1").seq(10L).deletedFor(new ArrayList<>()).build();
        Message msg2 = Message.builder().id("m2").seq(9L).deletedFor(new ArrayList<>()).build();
        Message msg3 = Message.builder().id("m3").seq(8L).deletedFor(new ArrayList<>()).build();

        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByConversationIdAndSeqLessThanOrderBySeqDesc(eq(CONV_ID), eq(11L), any(PageRequest.class)))
                .thenReturn(List.of(msg1, msg2, msg3));
        when(messageMapper.toMessageResponse(any(Message.class))).thenReturn(sampleMessageResponse);

        MessageListResponse response = messageService.getMessages(USER_A, CONV_ID, "11", 2);

        assertNotNull(response);
        assertEquals(2, response.items().size());
        assertTrue(response.hasNext());
        assertEquals("9", response.nextCursor());
    }

    @Test
    @DisplayName("Get messages - Invalid cursor throws INVALID_CURSOR")
    void testGetMessages_InvalidCursor() {
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.getMessages(USER_A, CONV_ID, "invalid_num", 20)
        );
        assertEquals(ErrorCode.INVALID_CURSOR, ex.getErrorCode());
    }

    // ==========================================
    // 3. Tests for updateMessage
    // ==========================================

    @Test
    @DisplayName("Update message - Success within 15 minutes")
    void testUpdateMessage_Success() {
        UpdateMessageRequest request = new UpdateMessageRequest("Noi dung da sua");
        sampleConversation.setLastMessage(LastMessage.builder().messageId(MSG_ID).contentPreview("Xin chao").build());

        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageMapper.toMessageResponse(any(Message.class))).thenReturn(sampleMessageResponse);

        MessageResponse response = messageService.updateMessage(USER_A, MSG_ID, request);

        assertNotNull(response);
        assertEquals("Noi dung da sua", sampleMessage.getContent());
        assertTrue(sampleMessage.isEdited());
        assertEquals("Noi dung da sua", sampleConversation.getLastMessage().getContentPreview());
        verify(conversationRepository).save(sampleConversation);
        verify(chatWebSocketService).sendNewMessageEvent(eq(sampleConversation), any(MessageResponse.class));
    }

    @Test
    @DisplayName("Update message - Forbidden if not sender")
    void testUpdateMessage_NotSender_ThrowsForbidden() {
        UpdateMessageRequest request = new UpdateMessageRequest("Noi dung da sua");
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.updateMessage(USER_B, MSG_ID, request)
        );
        assertEquals(ErrorCode.FORBIDDEN_OPERATION, ex.getErrorCode());
    }

    @Test
    @DisplayName("Update message - Non-text message throws CANNOT_EDIT_NON_TEXT_MESSAGE")
    void testUpdateMessage_NonTextMessage_ThrowsException() {
        sampleMessage.setType(MessageType.IMAGE);
        UpdateMessageRequest request = new UpdateMessageRequest("Noi dung da sua");
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.updateMessage(USER_A, MSG_ID, request)
        );
        assertEquals(ErrorCode.CANNOT_EDIT_NON_TEXT_MESSAGE, ex.getErrorCode());
    }

    @Test
    @DisplayName("Update message - Expired window (>15 mins) throws EDIT_WINDOW_EXPIRED")
    void testUpdateMessage_WindowExpired_ThrowsException() {
        sampleMessage.setCreatedAt(Instant.now().minus(20, ChronoUnit.MINUTES));
        UpdateMessageRequest request = new UpdateMessageRequest("Noi dung da sua");
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.updateMessage(USER_A, MSG_ID, request)
        );
        assertEquals(ErrorCode.EDIT_WINDOW_EXPIRED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Update message - Deleted message throws CANNOT_EDIT_DELETED_MESSAGE")
    void testUpdateMessage_DeletedMessage_ThrowsException() {
        sampleMessage.setDeleted(true);
        UpdateMessageRequest request = new UpdateMessageRequest("Noi dung da sua");
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.updateMessage(USER_A, MSG_ID, request)
        );
        assertEquals(ErrorCode.CANNOT_EDIT_DELETED_MESSAGE, ex.getErrorCode());
    }

    // ==========================================
    // 4. Tests for deleteMessage
    // ==========================================

    @Test
    @DisplayName("Delete message - Scope ME: adds current user to deletedFor")
    void testDeleteMessage_ScopeMe_Success() {
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));

        DeleteMessageResponse response = messageService.deleteMessage(USER_A, MSG_ID, "me");

        assertNotNull(response);
        assertEquals(MSG_ID, response.messageId());
        assertEquals("me", response.scope());
        assertFalse(response.deleted());
        assertTrue(sampleMessage.getDeletedFor().contains(USER_A));
        verify(messageRepository).save(sampleMessage);
        verify(chatWebSocketService, never()).sendNewMessageEvent(any(), any());
    }

    @Test
    @DisplayName("Delete message - Scope ALL by sender within 60 minutes: Success and tombstone")
    void testDeleteMessage_ScopeAll_SenderWithinWindow_Success() {
        sampleConversation.setLastMessage(LastMessage.builder().messageId(MSG_ID).contentPreview("Xin chao").build());

        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageMapper.toMessageResponse(any(Message.class))).thenReturn(sampleMessageResponse);

        DeleteMessageResponse response = messageService.deleteMessage(USER_A, MSG_ID, "all");

        assertNotNull(response);
        assertEquals("all", response.scope());
        assertTrue(response.deleted());
        assertTrue(sampleMessage.isDeleted());
        assertEquals("Tin nhắn đã bị thu hồi", sampleMessage.getContent());
        assertEquals(USER_A, sampleMessage.getDeletedBy());
        assertNotNull(sampleMessage.getDeletedAt());
        assertEquals("Tin nhắn đã bị thu hồi", sampleConversation.getLastMessage().getContentPreview());

        verify(messageRepository).save(sampleMessage);
        verify(conversationRepository).save(sampleConversation);
        verify(chatWebSocketService).sendNewMessageEvent(eq(sampleConversation), any(MessageResponse.class));
    }

    @Test
    @DisplayName("Delete message - Scope ALL by sender after 60 mins throws RECALL_WINDOW_EXPIRED")
    void testDeleteMessage_ScopeAll_SenderExpired_ThrowsException() {
        sampleMessage.setCreatedAt(Instant.now().minus(75, ChronoUnit.MINUTES));

        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.deleteMessage(USER_A, MSG_ID, "all")
        );
        assertEquals(ErrorCode.RECALL_WINDOW_EXPIRED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Delete message - Scope ALL in Group by ADMIN can recall other user's old message")
    void testDeleteMessage_ScopeAll_GroupAdminCanRecallAnytime() {
        Conversation groupConv = Conversation.builder()
                .id("group_conv_1")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId(USER_A).role(ParticipantRole.ADMIN).build(),
                        Participant.builder().userId(USER_B).role(ParticipantRole.MEMBER).build()
                ))
                .build();

        Message msgFromUserB = Message.builder()
                .id("msg_b_1")
                .conversationId("group_conv_1")
                .senderId(USER_B)
                .createdAt(Instant.now().minus(120, ChronoUnit.MINUTES))
                .build();

        when(messageRepository.findById("msg_b_1")).thenReturn(Optional.of(msgFromUserB));
        when(conversationRepository.findById("group_conv_1")).thenReturn(Optional.of(groupConv));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        DeleteMessageResponse response = messageService.deleteMessage(USER_A, "msg_b_1", "all");

        assertNotNull(response);
        assertEquals("all", response.scope());
        assertTrue(response.deleted());
        assertTrue(msgFromUserB.isDeleted());
        assertEquals(USER_A, msgFromUserB.getDeletedBy());
        verify(messageRepository).save(msgFromUserB);
    }

    @Test
    @DisplayName("Delete message - Scope ALL in Group by regular MEMBER on another's message throws FORBIDDEN_OPERATION")
    void testDeleteMessage_ScopeAll_GroupMemberCannotRecallOthersMessage() {
        Conversation groupConv = Conversation.builder()
                .id("group_conv_1")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId(USER_A).role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId(USER_B).role(ParticipantRole.MEMBER).build()
                ))
                .build();

        Message msgFromUserB = Message.builder()
                .id("msg_b_1")
                .conversationId("group_conv_1")
                .senderId(USER_B)
                .createdAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                .build();

        when(messageRepository.findById("msg_b_1")).thenReturn(Optional.of(msgFromUserB));
        when(conversationRepository.findById("group_conv_1")).thenReturn(Optional.of(groupConv));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.deleteMessage(USER_A, "msg_b_1", "all")
        );
        assertEquals(ErrorCode.FORBIDDEN_OPERATION, ex.getErrorCode());
    }

    @Test
    @DisplayName("Toggle reaction - Adds and removes emoji and broadcasts REACTION_UPDATED")
    void testToggleReaction_AddAndRemove() {
        sampleMessage.setReactions(new ArrayList<>());

        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageMapper.toMessageResponse(any(Message.class))).thenReturn(sampleMessageResponse);

        // 1. Add reaction
        MessageResponse added = messageService.toggleReaction(USER_B, CONV_ID, MSG_ID, new ToggleReactionRequest("❤️"));
        assertNotNull(added);
        assertEquals(1, added.reactions().size());
        assertEquals("❤️", added.reactions().get(0).emoji());
        assertEquals(1, added.reactions().get(0).count());
        assertTrue(added.reactions().get(0).reactedByMe());
        verify(chatWebSocketService).sendNewMessageEvent(eq(sampleConversation), any(ReactionUpdatedEventPayload.class));

        // 2. Toggle same emoji again -> removes reaction
        MessageResponse removed = messageService.toggleReaction(USER_B, CONV_ID, MSG_ID, new ToggleReactionRequest("❤️"));
        assertNotNull(removed);
        assertTrue(removed.reactions().isEmpty());
    }

    @Test
    @DisplayName("Toggle reaction - Non-member throws UNAUTHORIZED")
    void testToggleReaction_NonMember_ThrowsUnauthorized() {
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));

        AppException ex = assertThrows(AppException.class, () ->
                messageService.toggleReaction("stranger_id", CONV_ID, MSG_ID, new ToggleReactionRequest("👍"))
        );
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Send message - Archive + mute rule: keeps archived if muted, auto-unarchives if not muted")
    void testSendMessage_ArchiveAndMuteRule() {
        UserConversationState mutedArchived = UserConversationState.builder()
                .userId(USER_A)
                .conversationId(CONV_ID)
                .archived(true)
                .muted(true)
                .build();
        UserConversationState unmutedArchived = UserConversationState.builder()
                .userId(USER_B)
                .conversationId(CONV_ID)
                .archived(true)
                .muted(false)
                .build();

        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByConversationIdAndClientMsgId(CONV_ID, "cmsg_arch_1")).thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("msg_arch_1");
            return m;
        });
        when(userConversationStateRepository.findByConversationId(CONV_ID))
                .thenReturn(List.of(mutedArchived, unmutedArchived));
        when(messageMapper.toMessageResponse(any(Message.class))).thenReturn(sampleMessageResponse);

        messageService.sendMessage(USER_A, CONV_ID, new SendMessageRequest("cmsg_arch_1", MessageType.TEXT, "Hello", null));

        assertTrue(mutedArchived.isArchived(), "Muted conversation must remain archived on new message");
        assertFalse(unmutedArchived.isArchived(), "Unmuted conversation must auto-unarchive on new message");
    }

    @Test
    @DisplayName("Left/removed participant - Cannot send message & cannot read new messages after leftAt")
    void testLeftParticipantAccessRevokedForNewMessages() {
        Instant leftAt = Instant.now().minusSeconds(60);
        Conversation groupConv = Conversation.builder()
                .id("group_conv_left")
                .type(ConversationType.GROUP)
                .participants(List.of(
                        Participant.builder().userId(USER_A).role(ParticipantRole.OWNER).build(),
                        Participant.builder().userId(USER_B).role(ParticipantRole.MEMBER).leftAt(leftAt).build()
                ))
                .build();

        Message oldMsg = Message.builder()
                .id("msg_old")
                .conversationId("group_conv_left")
                .senderId(USER_A)
                .seq(1L)
                .type(MessageType.TEXT)
                .content("Before leaving")
                .createdAt(leftAt.minusSeconds(120))
                .build();
        Message newMsg = Message.builder()
                .id("msg_new")
                .conversationId("group_conv_left")
                .senderId(USER_A)
                .seq(2L)
                .type(MessageType.TEXT)
                .content("After leaving")
                .createdAt(Instant.now())
                .build();

        when(conversationRepository.findById("group_conv_left")).thenReturn(Optional.of(groupConv));
        when(messageRepository.findByConversationIdOrderBySeqDesc(eq("group_conv_left"), any(PageRequest.class)))
                .thenReturn(List.of(newMsg, oldMsg));
        when(messageMapper.toMessageResponse(oldMsg)).thenReturn(new MessageResponse(
                "msg_old", "group_conv_left", USER_A, "c1", 1L,
                MessageType.TEXT, "Before leaving", null, false, false, oldMsg.getCreatedAt(), oldMsg.getCreatedAt()
        ));

        AppException sendEx = assertThrows(AppException.class, () ->
                messageService.sendMessage(USER_B, "group_conv_left", new SendMessageRequest("cmsg_left", MessageType.TEXT, "Hi", null))
        );
        assertEquals(ErrorCode.UNAUTHORIZED, sendEx.getErrorCode());

        MessageListResponse history = messageService.getMessages(USER_B, "group_conv_left", null, 20);
        assertEquals(1, history.items().size());
        assertEquals("msg_old", history.items().get(0).id());
    }

    @Test
    @DisplayName("Get message by id - Member succeeds, non-member/deleted/deletedFor returns 404 MESSAGE_NOT_FOUND")
    void testGetMessageById_AccessAndDeletedChecks() {
        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageMapper.toMessageResponse(sampleMessage)).thenReturn(sampleMessageResponse);

        MessageResponse res = messageService.getMessageById(USER_A, MSG_ID);
        assertNotNull(res);
        assertEquals(MSG_ID, res.id());

        // Non-member -> 404 MESSAGE_NOT_FOUND
        AppException strangerEx = assertThrows(AppException.class, () ->
                messageService.getMessageById("stranger_id", MSG_ID)
        );
        assertEquals(ErrorCode.MESSAGE_NOT_FOUND, strangerEx.getErrorCode());

        // Deleted for me -> 404 MESSAGE_NOT_FOUND
        sampleMessage.setDeletedFor(List.of(USER_B));
        AppException deletedForMeEx = assertThrows(AppException.class, () ->
                messageService.getMessageById(USER_B, MSG_ID)
        );
        assertEquals(ErrorCode.MESSAGE_NOT_FOUND, deletedForMeEx.getErrorCode());

        // Recalled / deleted -> 404 MESSAGE_NOT_FOUND
        sampleMessage.setDeletedFor(Collections.emptyList());
        sampleMessage.setDeleted(true);
        AppException deletedAllEx = assertThrows(AppException.class, () ->
                messageService.getMessageById(USER_A, MSG_ID)
        );
        assertEquals(ErrorCode.MESSAGE_NOT_FOUND, deletedAllEx.getErrorCode());
    }

    @Test
    @DisplayName("Forward message - Partial success across targets, sets forwardedFrom and rejects deleted/limit")
    void testForwardMessage_PartialSuccessAndValidation() {
        Conversation targetConv1 = Conversation.builder()
                .id("conv_target_1")
                .type(ConversationType.DIRECT)
                .lastSeq(3L)
                .participants(List.of(
                        Participant.builder().userId(USER_A).role(ParticipantRole.MEMBER).build(),
                        Participant.builder().userId(USER_B).role(ParticipantRole.MEMBER).build()
                ))
                .build();

        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(conversationRepository.findById("conv_target_1")).thenReturn(Optional.of(targetConv1));
        when(conversationRepository.findById("conv_unauthorized")).thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("msg_fwd_1");
            return m;
        });

        ForwardMessageResponse response = messageService.forwardMessage(
                USER_A,
                MSG_ID,
                new ForwardMessageRequest(List.of("conv_target_1", "conv_unauthorized"))
        );

        assertEquals(MSG_ID, response.sourceMessageId());
        assertEquals(2, response.totalRequested());
        assertEquals(1, response.successCount());
        assertEquals(1, response.failureCount());
        assertTrue(response.results().get(0).success());
        assertNotNull(response.results().get(0).message().forwardedFrom());
        assertEquals(MSG_ID, response.results().get(0).message().forwardedFrom().getMessageId());
        assertFalse(response.results().get(1).success());
        verify(chatWebSocketService).sendNewMessageEvent(eq(targetConv1), any(MessageResponse.class));

        // Exceeding 5 targets throws FORWARD_LIMIT_EXCEEDED
        AppException limitEx = assertThrows(AppException.class, () ->
                messageService.forwardMessage(USER_A, MSG_ID,
                        new ForwardMessageRequest(List.of("c1", "c2", "c3", "c4", "c5", "c6")))
        );
        assertEquals(ErrorCode.FORWARD_LIMIT_EXCEEDED, limitEx.getErrorCode());

        // Recalled message throws CANNOT_FORWARD_DELETED_MESSAGE
        sampleMessage.setDeleted(true);
        AppException deletedEx = assertThrows(AppException.class, () ->
                messageService.forwardMessage(USER_A, MSG_ID, new ForwardMessageRequest(List.of("conv_target_1")))
        );
        assertEquals(ErrorCode.CANNOT_FORWARD_DELETED_MESSAGE, deletedEx.getErrorCode());
    }

    @Test
    @DisplayName("Get replies - Returns paginated replies ordered by seq asc with replyCount on parent")
    void testGetReplies_PaginatedAndReplyCount() {
        Message reply1 = Message.builder()
                .id("rep_1")
                .conversationId(CONV_ID)
                .senderId(USER_B)
                .seq(2L)
                .type(MessageType.TEXT)
                .content("Reply 1")
                .replyTo(MSG_ID)
                .createdAt(Instant.now())
                .build();
        Message reply2 = Message.builder()
                .id("rep_2")
                .conversationId(CONV_ID)
                .senderId(USER_A)
                .seq(3L)
                .type(MessageType.TEXT)
                .content("Reply 2")
                .replyTo(MSG_ID)
                .createdAt(Instant.now())
                .build();

        when(messageRepository.findById(MSG_ID)).thenReturn(Optional.of(sampleMessage));
        when(conversationRepository.findById(CONV_ID)).thenReturn(Optional.of(sampleConversation));
        when(messageRepository.findByReplyToAndDeletedFalseOrderBySeqAsc(eq(MSG_ID), any(PageRequest.class)))
                .thenReturn(List.of(reply1, reply2));
        when(messageRepository.countByReplyToAndDeletedFalse(MSG_ID)).thenReturn(2L);
        when(messageMapper.toMessageResponse(sampleMessage)).thenReturn(sampleMessageResponse);
        when(messageMapper.toMessageResponse(reply1)).thenReturn(new MessageResponse(
                "rep_1", CONV_ID, USER_B, "c_rep_1", 2L,
                MessageType.TEXT, "Reply 1", MSG_ID, false, false, reply1.getCreatedAt(), reply1.getCreatedAt()
        ));

        MessageListResponse repliesPage = messageService.getReplies(USER_A, MSG_ID, null, 1);
        assertEquals(1, repliesPage.items().size());
        assertTrue(repliesPage.hasNext());
        assertEquals("2", repliesPage.nextCursor());
        assertEquals("rep_1", repliesPage.items().get(0).id());

        MessageResponse parentDetail = messageService.getMessageById(USER_A, MSG_ID);
        assertEquals(2L, parentDetail.replyCount());
    }
}
