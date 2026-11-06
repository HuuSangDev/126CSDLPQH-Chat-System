package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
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
}
