package com.mongo.chatsystem.service.impl;

import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.entity.*;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.mapper.MessageMapper;
import com.mongo.chatsystem.repository.ConversationRepository;
import com.mongo.chatsystem.repository.MessageRepository;
import com.mongo.chatsystem.repository.UserConversationStateRepository;
import com.mongo.chatsystem.service.ChatWebSocketService;
import com.mongo.chatsystem.service.MessageService;
import org.springframework.data.domain.PageRequest;
import org.springframework.util.StringUtils;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE,makeFinal = true)
public class MessageServiceImpl implements MessageService {

    ConversationRepository conversationRepository;
    MessageRepository messageRepository;
    UserConversationStateRepository userConversationStateRepository;
    MessageMapper messageMapper;
    ChatWebSocketService chatWebSocketService;

    @Override
    @Transactional
    public MessageResponse sendMessage(String currentUserId,
                                       String conversationId,
                                       SendMessageRequest request) {

        Conversation conversation= conversationRepository
                .findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        boolean isParticipant = conversation.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId));
        if (!isParticipant) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        if (request.type() == MessageType.TEXT && !StringUtils.hasText(request.content())) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        Optional<Message> existingMessage = messageRepository
                .findByConversationIdAndClientMsgId(conversationId, request.clientMsgId());
        if (existingMessage.isPresent()) {
            log.info("Phát hiện client retry tin nhắn trùng lặp với clientMsgId: {}", request.clientMsgId());
            return messageMapper.toMessageResponse(existingMessage.get());
        }
        Instant now = Instant.now();
        long newSeq = (conversation.getLastSeq() != null ? conversation.getLastSeq() : 0L) + 1;

        Message message = Message.builder()
                .conversationId(conversationId)
                .senderId(currentUserId)
                .clientMsgId(request.clientMsgId())
                .seq(newSeq)
                .type(request.type())
                .content(request.content() != null ? request.content().trim() : null)
                .replyTo(request.replyTo())
                .edited(false)
                .deleted(false)
                .createdAt(now)
                .updatedAt(now)
                .build();
        Message savedMessage = messageRepository.save(message);


        conversation.setLastSeq(newSeq);
        conversation.setLastMessageAt(now);
        conversation.setUpdatedAt(now);
        conversation.setLastMessage(LastMessage.builder()
                .messageId(savedMessage.getId())
                .senderId(currentUserId)
                .contentPreview(truncateContentPreview(savedMessage.getContent()))
                .type(savedMessage.getType())
                .createdAt(now)
                .build());
        conversationRepository.save(conversation);

        updateParticipantsStates(conversation, currentUserId, newSeq, now);
        // 9. Bắn Event Real-time qua WebSocket tới toàn bộ thành viên
        MessageResponse response = messageMapper.toMessageResponse(savedMessage);
        chatWebSocketService.sendNewMessageEvent(conversation, response);


        return response;
    }

    @Override
    public MessageListResponse getMessages(String currentUserId,
                                           String conversationId,
                                           String nextCursor,
                                           int limit) {

        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }
        // 2. Kiểm tra user có phải là thành viên trong phòng chat hay không
        boolean isParticipant = conversation.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId));
        if (!isParticipant) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        int safeLimit = (limit <= 0 || limit > 50) ? 20 : limit;

        PageRequest pageRequest= PageRequest.of(0,safeLimit+1);

        List<Message>rawMessages;
        if (StringUtils.hasText(nextCursor)) {
            try {
                long cursorSeq = Long.parseLong(nextCursor.trim());
                rawMessages = messageRepository
                        .findByConversationIdAndSeqLessThanAndDeletedFalseOrderBySeqDesc(conversationId, cursorSeq, pageRequest);
            } catch (NumberFormatException e) {
                throw new AppException(ErrorCode.INVALID_CURSOR);
            }
        } else {
            rawMessages = messageRepository
                    .findByConversationIdAndDeletedFalseOrderBySeqDesc(conversationId, pageRequest);
        }

        boolean hasNext = rawMessages.size() > safeLimit;
        List<Message> messages = hasNext ? rawMessages.subList(0, safeLimit) : rawMessages;

        List<MessageResponse> items = messages.stream()
                .map(messageMapper::toMessageResponse)
                .toList();

        String calculatedNextCursor = null;
        if (hasNext && !messages.isEmpty()) {
            Message oldestMsgInPage = messages.get(messages.size() - 1);
            if (oldestMsgInPage.getSeq() != null) {
                calculatedNextCursor = String.valueOf(oldestMsgInPage.getSeq());
            }
        }

        return new MessageListResponse(items, calculatedNextCursor, hasNext);

    }

    private void updateParticipantsStates(Conversation conversation, String senderId, long newSeq, Instant now) {
        List<UserConversationState> states = userConversationStateRepository.findByConversationId(conversation.getId());
        for (UserConversationState state : states) {
            state.setLastMessageAt(now);
            state.setUpdatedAt(now);
            // Người gửi mặc nhiên đã đọc tin của chính mình
            if (state.getUserId().equals(senderId)) {
                state.setLastReadSeq(newSeq);
            }
            // Tự động bỏ ẩn cuộc trò chuyện khi có tin nhắn mới (seq > hiddenAtSeq)
            if (state.isHidden()) {
                if (state.getHiddenAtSeq() == null || newSeq > state.getHiddenAtSeq()) {
                    state.setHidden(false);
                    state.setHiddenAtSeq(null);
                    state.setHiddenAt(null);
                    log.info("Tự động bỏ ẩn hội thoại [{}] cho user [{}] do có tin nhắn mới seq [{}]",
                            conversation.getId(), state.getUserId(), newSeq);
                }
            }
        }
        userConversationStateRepository.saveAll(states);
    }

    private String truncateContentPreview(String content) {
        if (!StringUtils.hasText(content)) {
            return "";
        }
        return content.length() > 100 ? content.substring(0, 97) + "..." : content;
    }
}
