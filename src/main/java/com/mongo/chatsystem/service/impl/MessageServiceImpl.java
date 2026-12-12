package com.mongo.chatsystem.service.impl;

import com.mongo.chatsystem.dto.request.message.ForwardMessageRequest;
import com.mongo.chatsystem.dto.request.message.SendMessageRequest;
import com.mongo.chatsystem.dto.request.message.ToggleReactionRequest;
import com.mongo.chatsystem.dto.request.message.UpdateMessageRequest;
import com.mongo.chatsystem.dto.response.message.DeleteMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResponse;
import com.mongo.chatsystem.dto.response.message.ForwardMessageResultItem;
import com.mongo.chatsystem.dto.response.message.MessageListResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
import com.mongo.chatsystem.dto.response.message.ReactionResponse;
import com.mongo.chatsystem.dto.response.message.ReactionUpdatedEventPayload;
import com.mongo.chatsystem.entity.*;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.mapper.MessageMapper;
import com.mongo.chatsystem.repository.ConversationRepository;
import com.mongo.chatsystem.repository.MessageRepository;
import com.mongo.chatsystem.repository.UserConversationStateRepository;
import com.mongo.chatsystem.service.ChatWebSocketService;
import com.mongo.chatsystem.service.MessageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.util.StringUtils;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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

    public static final int MAX_FORWARD_CONVERSATIONS = 5;

    @NonFinal
    @Value("${chat.message.edit-window-minutes:15}")
    long editWindowMinutes = 15;

    @NonFinal
    @Value("${chat.message.recall-window-minutes:60}")
    long recallWindowMinutes = 60;

    @Override
    @Transactional
    public MessageResponse sendMessage(String currentUserId,
                                       String conversationId,
                                       SendMessageRequest request) {
        Conversation conversation = conversationRepository
                .findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        boolean isParticipant = conversation.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null);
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

        return persistAndDispatchMessage(
                conversation,
                currentUserId,
                request.clientMsgId(),
                request.type(),
                request.content() != null ? request.content().trim() : null,
                null,
                request.replyTo(),
                null
        );
    }

    private MessageResponse dispatchMessage(
            String currentUserId,
            String conversationId,
            String clientMsgId,
            MessageType type,
            String content,
            List<Attachment> attachments,
            String replyTo,
            ForwardedFrom forwardedFrom
    ) {
        Conversation conversation = conversationRepository
                .findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        boolean isParticipant = conversation.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null);
        if (!isParticipant) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        return persistAndDispatchMessage(
                conversation, currentUserId, clientMsgId, type, content, attachments, replyTo, forwardedFrom
        );
    }

    private MessageResponse persistAndDispatchMessage(
            Conversation conversation,
            String currentUserId,
            String clientMsgId,
            MessageType type,
            String content,
            List<Attachment> attachments,
            String replyTo,
            ForwardedFrom forwardedFrom
    ) {
        String conversationId = conversation.getId();

        Instant now = Instant.now();
        long newSeq = (conversation.getLastSeq() != null ? conversation.getLastSeq() : 0L) + 1;

        Message message = Message.builder()
                .conversationId(conversationId)
                .senderId(currentUserId)
                .clientMsgId(clientMsgId)
                .seq(newSeq)
                .type(type)
                .content(content)
                .attachments(attachments != null ? List.copyOf(attachments) : Collections.emptyList())
                .replyTo(replyTo)
                .forwardedFrom(forwardedFrom)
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
        MessageResponse response = toMessageResponseForUser(savedMessage, currentUserId, 0L);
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
        com.mongo.chatsystem.entity.Participant participant = conversation.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        Instant leftAt = participant.getLeftAt();

        int safeLimit = (limit <= 0 || limit > 50) ? 20 : limit;

        PageRequest pageRequest= PageRequest.of(0,safeLimit+1);

        List<Message>rawMessages;
        if (StringUtils.hasText(nextCursor)) {
            try {
                long cursorSeq = Long.parseLong(nextCursor.trim());
                rawMessages = messageRepository
                        .findByConversationIdAndSeqLessThanOrderBySeqDesc(conversationId, cursorSeq, pageRequest);
            } catch (NumberFormatException e) {
                throw new AppException(ErrorCode.INVALID_CURSOR);
            }
        } else {
            rawMessages = messageRepository
                    .findByConversationIdOrderBySeqDesc(conversationId, pageRequest);
        }
                            
        boolean hasNext = rawMessages.size() > safeLimit;
        List<Message> messages = hasNext ? rawMessages.subList(0, safeLimit) : rawMessages;

        Map<String, Long> replyCounts = buildReplyCountMap(messages);
        List<MessageResponse> items = messages.stream()
                .filter(msg -> leftAt == null || msg.getCreatedAt() == null || !msg.getCreatedAt().isAfter(leftAt))
                .filter(msg -> msg.getDeletedFor() == null || !msg.getDeletedFor().contains(currentUserId))
                .map(msg -> toMessageResponseForUser(msg, currentUserId, replyCounts.getOrDefault(msg.getId(), 0L)))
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

    @Override
    public MessageResponse getMessageById(String currentUserId, String messageId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        if (message.isDeleted() || (message.getDeletedFor() != null && message.getDeletedFor().contains(currentUserId))) {
            throw new AppException(ErrorCode.MESSAGE_NOT_FOUND);
        }

        Conversation conversation = conversationRepository.findById(message.getConversationId())
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.MESSAGE_NOT_FOUND);
        }

        com.mongo.chatsystem.entity.Participant participant = conversation.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        if (participant.getLeftAt() != null
                && message.getCreatedAt() != null
                && message.getCreatedAt().isAfter(participant.getLeftAt())) {
            throw new AppException(ErrorCode.MESSAGE_NOT_FOUND);
        }

        long replyCount = messageRepository.countByReplyToAndDeletedFalse(messageId);
        return toMessageResponseForUser(message, currentUserId, replyCount);
    }

    @Override
    public ForwardMessageResponse forwardMessage(String currentUserId,
                                                 String messageId,
                                                 ForwardMessageRequest request) {
        if (request == null || request.conversationIds() == null || request.conversationIds().isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        Set<String> uniqueTargets = request.conversationIds().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (uniqueTargets.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        if (uniqueTargets.size() > MAX_FORWARD_CONVERSATIONS) {
            throw new AppException(ErrorCode.FORWARD_LIMIT_EXCEEDED);
        }

        Message sourceMessage = messageRepository.findById(messageId)
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        if (sourceMessage.isDeleted()
                || (sourceMessage.getDeletedFor() != null && sourceMessage.getDeletedFor().contains(currentUserId))) {
            throw new AppException(ErrorCode.CANNOT_FORWARD_DELETED_MESSAGE);
        }

        Conversation sourceConversation = conversationRepository.findById(sourceMessage.getConversationId())
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (sourceConversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        Participant sourceParticipant = sourceConversation.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));

        if (sourceParticipant.getLeftAt() != null
                && sourceMessage.getCreatedAt() != null
                && sourceMessage.getCreatedAt().isAfter(sourceParticipant.getLeftAt())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        ForwardedFrom forwardedFrom = ForwardedFrom.builder()
                .messageId(sourceMessage.getId())
                .senderId(sourceMessage.getSenderId())
                .conversationId(sourceMessage.getConversationId())
                .build();

        List<ForwardMessageResultItem> results = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (String targetConvId : uniqueTargets) {
            try {
                MessageResponse sent = dispatchMessage(
                        currentUserId,
                        targetConvId,
                        "fwd_" + UUID.randomUUID(),
                        sourceMessage.getType(),
                        sourceMessage.getContent(),
                        sourceMessage.getAttachments(),
                        null,
                        forwardedFrom
                );
                results.add(new ForwardMessageResultItem(targetConvId, true, sent, null));
                successCount++;
            } catch (Exception ex) {
                results.add(new ForwardMessageResultItem(targetConvId, false, null, ex.getMessage()));
                failureCount++;
            }
        }

        return new ForwardMessageResponse(
                sourceMessage.getId(),
                uniqueTargets.size(),
                successCount,
                failureCount,
                results
        );
    }

    @Override
    public MessageListResponse getReplies(String currentUserId,
                                          String messageId,
                                          String cursor,
                                          int limit) {
        Message parentMessage = messageRepository.findById(messageId)
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        Conversation conversation = conversationRepository.findById(parentMessage.getConversationId())
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        Participant participant = conversation.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        Instant leftAt = participant.getLeftAt();

        int safeLimit = (limit <= 0 || limit > 50) ? 20 : limit;
        PageRequest pageRequest = PageRequest.of(0, safeLimit + 1);

        List<Message> rawReplies;
        if (StringUtils.hasText(cursor)) {
            try {
                long cursorSeq = Long.parseLong(cursor.trim());
                rawReplies = messageRepository
                        .findByReplyToAndSeqGreaterThanAndDeletedFalseOrderBySeqAsc(messageId, cursorSeq, pageRequest);
            } catch (NumberFormatException e) {
                throw new AppException(ErrorCode.INVALID_CURSOR);
            }
        } else {
            rawReplies = messageRepository
                    .findByReplyToAndDeletedFalseOrderBySeqAsc(messageId, pageRequest);
        }

        boolean hasNext = rawReplies.size() > safeLimit;
        List<Message> replies = hasNext ? rawReplies.subList(0, safeLimit) : rawReplies;

        List<MessageResponse> items = replies.stream()
                .filter(msg -> leftAt == null || msg.getCreatedAt() == null || !msg.getCreatedAt().isAfter(leftAt))
                .filter(msg -> msg.getDeletedFor() == null || !msg.getDeletedFor().contains(currentUserId))
                .map(msg -> toMessageResponseForUser(msg, currentUserId, 0L))
                .toList();

        String nextCursor = null;
        if (hasNext && !replies.isEmpty()) {
            Message lastReply = replies.get(replies.size() - 1);
            if (lastReply.getSeq() != null) {
                nextCursor = String.valueOf(lastReply.getSeq());
            }
        }

        return new MessageListResponse(items, nextCursor, hasNext);
    }

    @Override
    @Transactional
    public MessageResponse updateMessage(String currentUserId,
                                         String messageId,
                                         UpdateMessageRequest request) {

        Message message= messageRepository
                .findById(messageId).orElseThrow(()
                        -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        if(!message.getSenderId().equals(currentUserId))
            throw new AppException(ErrorCode.FORBIDDEN_OPERATION);

        if (message.getType() != MessageType.TEXT)
            throw new AppException(ErrorCode.CANNOT_EDIT_NON_TEXT_MESSAGE);


        if (message.isDeleted())
            throw new AppException(ErrorCode.CANNOT_EDIT_DELETED_MESSAGE);

        Instant cutoffTime= message.getCreatedAt()
                .plus(editWindowMinutes, ChronoUnit.MINUTES);

        if (Instant.now().isAfter(cutoffTime))
        {
            log.warn("User [{}] cố gắng sửa tin nhắn [{}] đã hết hạn sửa (quá {} phút)",
                    currentUserId, messageId, editWindowMinutes);
            throw new AppException(ErrorCode.EDIT_WINDOW_EXPIRED);
        }

        Instant now = Instant.now();
        String newContent = request.content().trim();

        message.setContent(newContent);
        message.setEdited(true);
        message.setUpdatedAt(now);

        Message updateMessage= messageRepository.save(message);

        Conversation conversation = conversationRepository.findById(message.getConversationId())
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (conversation.getLastMessage() != null && message.getId().equals(conversation.getLastMessage().getMessageId())) {
            conversation.getLastMessage().setContentPreview(truncateContentPreview(newContent));
            conversation.setUpdatedAt(now);
            conversationRepository.save(conversation);
        }

        MessageResponse messageResponse= messageMapper.toMessageResponse(updateMessage);

        chatWebSocketService.sendNewMessageEvent(conversation, messageResponse);

        return messageResponse;

    }

    @Override
    public DeleteMessageResponse deleteMessage(String currentUserId,
                                               String messageId,
                                               String scope) {

        Message message=messageRepository.findById(messageId)
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        Conversation conversation= conversationRepository.findById(message.getConversationId())
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        Participant currentParticipant=conversation.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));


        Instant now = Instant.now();
        String safeScope = (scope != null && scope.equalsIgnoreCase("all")) ? "all" : "me";

        if ("me".equals(safeScope)) {
            if (message.getDeletedFor() == null) {
                message.setDeletedFor(new java.util.ArrayList<>());
            }
            if (!message.getDeletedFor().contains(currentUserId)) {
                message.getDeletedFor().add(currentUserId);
                messageRepository.save(message);
                log.info("User [{}] đã ẩn tin nhắn [{}] phía mình", currentUserId, messageId);
            }
            return new DeleteMessageResponse(messageId, conversation.getId(), "me", false, null);
        }


        boolean isSender = message.getSenderId().equals(currentUserId);
        boolean isGroupAdminOrOwner=conversation.getType() == ConversationType.GROUP
                && (currentParticipant.getRole() == ParticipantRole.ADMIN || currentParticipant.getRole() == ParticipantRole.OWNER);


        if (!isSender && !isGroupAdminOrOwner)
            throw new AppException(ErrorCode.FORBIDDEN_OPERATION);

        if (isSender && !isGroupAdminOrOwner)
        {
            Instant cutoffTime= message.getCreatedAt().plus(recallWindowMinutes,ChronoUnit.MINUTES);

            if (now.isAfter(cutoffTime))
            {
                log.warn("User [{}] cố gắng thu hồi tin nhắn [{}] đã quá thời hạn ({} phút)",
                        currentUserId, messageId, recallWindowMinutes);
                throw new AppException(ErrorCode.RECALL_WINDOW_EXPIRED);
            }
        }

        message.setDeleted(true);
        message.setDeletedAt(now);
        message.setDeletedBy(currentUserId);
        message.setContent("Tin nhắn đã bị thu hồi");

        message.setAttachments(Collections.emptyList());

        message.setUpdatedAt(now);
        Message savedMessage = messageRepository.save(message);


        if (conversation.getLastMessage() != null && messageId.equals(conversation.getLastMessage().getMessageId())) {
            conversation.getLastMessage().setContentPreview("Tin nhắn đã bị thu hồi");
            conversation.setUpdatedAt(now);
            conversationRepository.save(conversation);
        }
        MessageResponse socketPayload = messageMapper.toMessageResponse(savedMessage);
        chatWebSocketService.sendNewMessageEvent(conversation, socketPayload);

        log.info("Tin nhắn [{}] đã được thu hồi cho mọi người bởi user [{}]", messageId, currentUserId);
        return new DeleteMessageResponse(messageId, conversation.getId(), "all", true, now);

    }

    @Override
    @Transactional
    public MessageResponse toggleReaction(String currentUserId,
                                          String conversationId,
                                          String messageId,
                                          ToggleReactionRequest request) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (conversation.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        boolean isParticipant = conversation.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null);
        if (!isParticipant) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new AppException(ErrorCode.MESSAGE_NOT_FOUND));

        if (!conversationId.equals(message.getConversationId())) {
            throw new AppException(ErrorCode.MESSAGE_NOT_FOUND);
        }
        if (message.isDeleted() || message.getType() == MessageType.SYSTEM) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        String emoji = request.emoji().trim();
        if (message.getReactions() == null) {
            message.setReactions(new ArrayList<>());
        }

        Optional<MessageReaction> existingOpt = message.getReactions().stream()
                .filter(r -> emoji.equals(r.getEmoji()))
                .findFirst();

        if (existingOpt.isPresent()) {
            MessageReaction reaction = existingOpt.get();
            if (reaction.getUserIds() == null) {
                reaction.setUserIds(new ArrayList<>());
            }
            if (reaction.getUserIds().contains(currentUserId)) {
                reaction.getUserIds().remove(currentUserId);
                if (reaction.getUserIds().isEmpty()) {
                    message.getReactions().remove(reaction);
                }
            } else {
                reaction.getUserIds().add(currentUserId);
            }
        } else {
            List<String> userIds = new ArrayList<>();
            userIds.add(currentUserId);
            message.getReactions().add(MessageReaction.builder()
                    .emoji(emoji)
                    .userIds(userIds)
                    .build());
        }

        Message saved = messageRepository.save(message);

        List<ReactionResponse> reactionResponsesForSocket = buildReactionResponses(saved, null);
        ReactionUpdatedEventPayload eventPayload = new ReactionUpdatedEventPayload(
                conversationId,
                saved.getId(),
                reactionResponsesForSocket,
                Instant.now()
        );
        try {
            chatWebSocketService.sendNewMessageEvent(conversation, eventPayload);
        } catch (Exception ex) {
            log.warn("Không thể gửi WebSocket event REACTION_UPDATED: {}", ex.getMessage());
        }

        return toMessageResponseForUser(saved, currentUserId);
    }

    private MessageResponse toMessageResponseForUser(Message msg, String currentUserId) {
        return toMessageResponseForUser(msg, currentUserId, 0L);
    }

    private MessageResponse toMessageResponseForUser(Message msg, String currentUserId, long replyCount) {
        MessageResponse base = messageMapper.toMessageResponse(msg);
        boolean hasReactions = msg.getReactions() != null && !msg.getReactions().isEmpty();
        boolean hasForwarded = msg.getForwardedFrom() != null;
        if (base != null && !hasReactions && !hasForwarded && replyCount == 0L) {
            return base;
        }
        List<ReactionResponse> reactions = hasReactions ? buildReactionResponses(msg, currentUserId) : Collections.emptyList();
        if (base != null) {
            return new MessageResponse(
                    base.id(),
                    base.conversationId(),
                    base.senderId(),
                    base.clientMsgId(),
                    base.seq(),
                    base.type(),
                    base.content(),
                    base.replyTo(),
                    base.edited(),
                    base.deleted(),
                    base.createdAt(),
                    base.updatedAt(),
                    reactions,
                    msg.getForwardedFrom(),
                    replyCount
            );
        }
        return new MessageResponse(
                msg.getId(),
                msg.getConversationId(),
                msg.getSenderId(),
                msg.getClientMsgId(),
                msg.getSeq() != null ? msg.getSeq() : 0L,
                msg.getType(),
                msg.getContent(),
                msg.getReplyTo(),
                msg.isEdited(),
                msg.isDeleted(),
                msg.getCreatedAt(),
                msg.getUpdatedAt(),
                reactions,
                msg.getForwardedFrom(),
                replyCount
        );
    }

    private Map<String, Long> buildReplyCountMap(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return Collections.emptyMap();
        }
        List<String> ids = messages.stream()
                .map(Message::getId)
                .filter(StringUtils::hasText)
                .toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Message> replies = messageRepository.findByReplyToInAndDeletedFalse(ids);
        if (replies == null || replies.isEmpty()) {
            return Collections.emptyMap();
        }
        return replies.stream()
                .filter(r -> StringUtils.hasText(r.getReplyTo()))
                .collect(Collectors.groupingBy(Message::getReplyTo, Collectors.counting()));
    }

    private List<ReactionResponse> buildReactionResponses(Message msg, String currentUserId) {
        if (msg.getReactions() == null || msg.getReactions().isEmpty()) {
            return Collections.emptyList();
        }
        return msg.getReactions().stream()
                .map(r -> {
                    List<String> ids = r.getUserIds() != null ? List.copyOf(r.getUserIds()) : Collections.emptyList();
                    boolean reactedByMe = currentUserId != null && ids.contains(currentUserId);
                    return new ReactionResponse(r.getEmoji(), ids.size(), ids, reactedByMe);
                })
                .toList();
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
            // Quy tắc 3.4.7: Giữ nguyên archived nếu đang muted (còn hiệu lực), ngược lại tự động bỏ lưu trữ
            if (state.isArchived()) {
                boolean activelyMuted = state.isMuted()
                        && (state.getMutedUntil() == null || state.getMutedUntil().isAfter(now));
                if (!activelyMuted) {
                    state.setArchived(false);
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
