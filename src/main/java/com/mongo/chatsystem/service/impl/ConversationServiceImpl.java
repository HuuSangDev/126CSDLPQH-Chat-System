package com.mongo.chatsystem.service.impl;

import com.mongo.chatsystem.dto.request.conversation.AddMembersRequest;
import com.mongo.chatsystem.dto.request.conversation.ArchiveConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.ConversationCursor;
import com.mongo.chatsystem.dto.request.conversation.CreateConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.LeaveGroupRequest;
import com.mongo.chatsystem.dto.request.conversation.MarkReadRequest;
import com.mongo.chatsystem.dto.request.conversation.MemberCursor;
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
import com.mongo.chatsystem.dto.response.conversation.LastMessageResponse;
import com.mongo.chatsystem.dto.response.conversation.LeaveGroupResponse;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.conversation.MemberAddedEventPayload;
import com.mongo.chatsystem.dto.response.conversation.MemberRemovedEventPayload;
import com.mongo.chatsystem.dto.response.conversation.MemberUpdatedEventPayload;
import com.mongo.chatsystem.dto.response.conversation.MessageReadEventPayload;
import com.mongo.chatsystem.dto.response.conversation.OtherUserResponse;
import com.mongo.chatsystem.dto.response.conversation.ParticipantResponse;
import com.mongo.chatsystem.dto.response.conversation.RemoveMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.SkippedMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.UpdateMemberRoleResponse;
import com.mongo.chatsystem.dto.response.message.MessageResponse;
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
import com.mongo.chatsystem.service.ChatWebSocketService;
import com.mongo.chatsystem.service.ConversationService;
import com.mongo.chatsystem.service.PresenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final UserConversationStateRepository userConversationStateRepository;
    private final MessageRepository messageRepository;
    private final ChatWebSocketService chatWebSocketService;
    private final PresenceService presenceService;
    private final MessageMapper messageMapper;

    @Override
    public ConversationResponse createConversation(String currentUserId, CreateConversationRequest request) {
        Set<String> targetMemberIds = request.getTargetMemberIds();

        if (targetMemberIds.isEmpty()) {
            throw new AppException(ErrorCode.CONVERSATION_MEMBERS_REQUIRED);
        }

        // 3. Kiểm tra A có đang tự tạo conversation với chính mình không
        if (targetMemberIds.contains(currentUserId)) {
            throw new AppException(ErrorCode.CANNOT_CHAT_WITH_YOURSELF);
        }

        // Xác thực người dùng hiện tại A tồn tại và active
        User userA = userRepository.findById(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (!userA.isActive()) {
            throw new AppException(ErrorCode.USER_INACTIVE);
        }

        // Phân nhánh loại cuộc trò chuyện:
        // 1. Ưu tiên theo type nếu client truyền rõ ràng (ví dụ: type = GROUP)
        // 2. Nếu không truyền type: 1 member -> DIRECT, > 1 member -> GROUP
        if (request.getType() == ConversationType.GROUP || (request.getType() == null && targetMemberIds.size() > 1)) {
            return createGroupConversation(currentUserId, targetMemberIds, request);
        } else {
            if (targetMemberIds.size() > 1) {
                throw new AppException(ErrorCode.INVALID_REQUEST);
            }
            String targetUserId = targetMemberIds.iterator().next();
            return createOrGetDirectConversation(currentUserId, targetUserId);
        }
    }

    /**
     * Tạo hoặc lấy lại cuộc trò chuyện 1-1 (DIRECT) đảm bảo tính Idempotency và an toàn Race Condition.
     */
    private ConversationResponse createOrGetDirectConversation(String currentUserId, String targetUserId) {
        // 2. Kiểm tra B có tồn tại và đang active không
        User userB = userRepository.findById(targetUserId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (!userB.isActive()) {
            throw new AppException(ErrorCode.USER_INACTIVE);
        }

        // Chuẩn hóa cặp User ID (A, B) sắp xếp theo thứ tự từ điển để [A, B] == [B, A]
        String directKey = Stream.of(currentUserId, targetUserId)
                .sorted()
                .collect(Collectors.joining("_"));

        // 4 & 5. Tìm conversation DIRECT đã tồn tại giữa A và B
        Optional<Conversation> existingConversation = conversationRepository.findByDirectKey(directKey);
        if (existingConversation.isPresent()) {
            log.info("Cuộc trò chuyện DIRECT giữa [{}] và [{}] đã tồn tại, trả về conversation hiện có: {}",
                    currentUserId, targetUserId, existingConversation.get().getId());
            return toConversationResponse(existingConversation.get());
        }

        Instant now = Instant.now();

        // 6. Tạo conversation mới với A và B (cả 2 đều có role MEMBER)
        Participant participantA = Participant.builder()
                .userId(currentUserId)
                .role(ParticipantRole.MEMBER)
                .joinedAt(now)
                .build();

        Participant participantB = Participant.builder()
                .userId(targetUserId)
                .role(ParticipantRole.MEMBER)
                .joinedAt(now)
                .build();

        Conversation newDirectConv = Conversation.builder()
                .type(ConversationType.DIRECT)
                .directKey(directKey)
                .name(null)
                .avatar(null)
                .createdBy(currentUserId)
                .participants(List.of(participantA, participantB))
                .lastSeq(0L)
                .lastMessageAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();

        try {
            Conversation saved = conversationRepository.save(newDirectConv);
            log.info("Đã tạo mới cuộc trò chuyện DIRECT thành công: {}", saved.getId());

            // Khởi tạo state riêng cho cả 2 người dùng
            initStatesForParticipants(saved, List.of(participantA, participantB), now);

            ConversationResponse response = toConversationResponse(saved);
            try {
                chatWebSocketService.sendConversationEvent(saved, response);
            } catch (Exception ex) {
                log.warn("Không thể gửi websocket event createDirect: {}", ex.getMessage());
            }

            return response;
        } catch (DuplicateKeyException e) {
            // Xử lý Race Condition: Nếu có 2 request đồng thời tạo DIRECT cùng lúc
            log.warn("Phát hiện Race Condition khi tạo DIRECT conversation với directKey [{}]. Truy vấn lại...", directKey);
            return conversationRepository.findByDirectKey(directKey)
                    .map(this::toConversationResponse)
                    .orElseThrow(() -> e);
        }
    }

    /**
     * Tạo nhóm chat (GROUP): A là OWNER, các thành viên còn lại là MEMBER.
     */
    private ConversationResponse createGroupConversation(String currentUserId, Set<String> targetMemberIds, CreateConversationRequest request) {
        String groupName = request.getName();
        if (groupName == null || groupName.trim().isEmpty()) {
            throw new AppException(ErrorCode.GROUP_NAME_REQUIRED);
        }

        // Kiểm tra tất cả các thành viên B, C, D có tồn tại và đang active không
        List<User> targetUsers = userRepository.findAllById(targetMemberIds);
        if (targetUsers.size() != targetMemberIds.size()) {
            throw new AppException(ErrorCode.USER_NOT_EXISTED);
        }

        for (User member : targetUsers) {
            if (!member.isActive()) {
                throw new AppException(ErrorCode.USER_INACTIVE);
            }
        }

        Instant now = Instant.now();
        List<Participant> participants = new ArrayList<>();

        // A là OWNER
        Participant owner = Participant.builder()
                .userId(currentUserId)
                .role(ParticipantRole.OWNER)
                .joinedAt(now)
                .build();
        participants.add(owner);

        // B, C, D là MEMBER
        for (String memberId : targetMemberIds) {
            participants.add(Participant.builder()
                    .userId(memberId)
                    .role(ParticipantRole.MEMBER)
                    .joinedAt(now)
                    .build());
        }

        Conversation groupConv = Conversation.builder()
                .type(ConversationType.GROUP)
                .directKey(null) // Group không có directKey
                .name(groupName.trim())
                .avatar(request.getAvatar())
                .createdBy(currentUserId)
                .participants(participants)
                .lastSeq(0L)
                .lastMessageAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();

        Conversation saved = conversationRepository.save(groupConv);
        log.info("Đã tạo nhóm chat GROUP [{}] thành công với id: {}", saved.getName(), saved.getId());

        // Khởi tạo state riêng cho tất cả thành viên trong nhóm
        initStatesForParticipants(saved, participants, now);

        ConversationResponse response = toConversationResponse(saved);
        try {
            chatWebSocketService.sendConversationEvent(saved, response);
        } catch (Exception ex) {
            log.warn("Không thể gửi websocket event createGroup: {}", ex.getMessage());
        }

        return response;
    }

    /**
     * Đồng bộ tạo bản ghi trạng thái riêng (UserConversationState) cho các thành viên.
     */
    private void initStatesForParticipants(Conversation conversation, List<Participant> participants, Instant now) {
        List<UserConversationState> states = new ArrayList<>();
        for (Participant p : participants) {
            states.add(UserConversationState.builder()
                    .userId(p.getUserId())
                    .conversationId(conversation.getId())
                    .pinned(false)
                    .muted(false)
                    .archived(false)
                    .hidden(false)
                    .lastReadSeq(0L)
                    .myRole(p.getRole())
                    .lastMessageAt(now)
                    .updatedAt(now)
                    .build());
        }
        try {
            userConversationStateRepository.saveAll(states);
        } catch (Exception ex) {
            log.warn("Không thể lưu states ban đầu cho conversation {}: {}", conversation.getId(), ex.getMessage());
        }
    }

    @Override
    public ConversationResponse getConversationById(String currentUserId, String conversationId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        boolean isParticipant = conversation.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null);
        if (!isParticipant) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        return toConversationResponse(conversation);
    }

    @Override
    public List<ConversationResponse> getMyConversations(String currentUserId) {
        PageRequest pageRequest = PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "updatedAt"));
        List<Conversation> conversations = conversationRepository.findByParticipantUserId(currentUserId, pageRequest);
        return conversations.stream()
                .map(this::toConversationResponse)
                .toList();
    }

    @Override
    public ConversationListResponse getConversations(String currentUserId, String cursorStr, int limit, Boolean archived) {
        int safeLimit = (limit <= 0 || limit > 50) ? 20 : limit;
        boolean filterArchived = archived != null && archived;

        ConversationCursor cursor = ConversationCursor.fromBase64(cursorStr);

        // Lấy dư 1 phần tử (limit + 1) để xác định hasNext
        List<UserConversationState> rawStates = userConversationStateRepository.findStatesWithCursor(
                currentUserId, filterArchived, cursor, safeLimit + 1
        );

        boolean hasNext = rawStates.size() > safeLimit;
        List<UserConversationState> states = hasNext ? rawStates.subList(0, safeLimit) : rawStates;

        String nextCursor = null;
        if (hasNext && !states.isEmpty()) {
            UserConversationState lastState = states.get(states.size() - 1);
            nextCursor = ConversationCursor.builder()
                    .pinned(lastState.isPinned())
                    .lastMessageAt(lastState.getLastMessageAt())
                    .id(lastState.getId())
                    .build()
                    .toBase64();
        }

        if (states.isEmpty()) {
            return ConversationListResponse.builder()
                    .items(Collections.emptyList())
                    .nextCursor(null)
                    .hasNext(false)
                    .build();
        }

        // 1. Gom tất cả conversationIds và query batch ($in) 1 lần duy nhất
        List<String> convIds = states.stream().map(UserConversationState::getConversationId).toList();
        Map<String, Conversation> convMap = conversationRepository.findAllById(convIds).stream()
                .collect(Collectors.toMap(Conversation::getId, Function.identity()));

        // 2. Gom tất cả otherUserIds của các cuộc trò chuyện DIRECT để query batch users ($in)
        Set<String> otherUserIds = new HashSet<>();
        for (UserConversationState state : states) {
            Conversation conv = convMap.get(state.getConversationId());
            if (conv != null && conv.getType() == ConversationType.DIRECT) {
                conv.getParticipants().stream()
                        .map(Participant::getUserId)
                        .filter(uId -> !uId.equals(currentUserId))
                        .forEach(otherUserIds::add);
            }
        }

        Map<String, User> otherUsersMap = userRepository.findAllById(otherUserIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        // 3. Ghép nối kết quả (Enrich data)
        List<ConversationSummaryResponse> items = new ArrayList<>();
        for (UserConversationState state : states) {
            Conversation conv = convMap.get(state.getConversationId());
            if (conv == null) continue;

            String name = null;
            String avatar = null;

            if (conv.getType() == ConversationType.DIRECT) {
                String otherUserId = conv.getParticipants().stream()
                        .map(Participant::getUserId)
                        .filter(uId -> !uId.equals(currentUserId))
                        .findFirst()
                        .orElse(null);

                User otherUser = otherUserId != null ? otherUsersMap.get(otherUserId) : null;
                if (otherUser != null) {
                    name = otherUser.getDisplayName() != null ? otherUser.getDisplayName() : otherUser.getUsername();
                    avatar = otherUser.getAvatar();
                }
            } else {
                name = conv.getName();
                avatar = conv.getAvatar();
            }

            LastMessageResponse lastMessageResponse = null;
            if (conv.getLastMessage() != null) {
                lastMessageResponse = LastMessageResponse.builder()
                        .id(conv.getLastMessage().getMessageId())
                        .senderId(conv.getLastMessage().getSenderId())
                        .content(conv.getLastMessage().getContentPreview())
                        .type(conv.getLastMessage().getType())
                        .createdAt(conv.getLastMessage().getCreatedAt())
                        .build();
            }

            long lastSeq = conv.getLastSeq() != null ? conv.getLastSeq() : 0L;
            long unreadCount = Math.max(0, lastSeq - state.getLastReadSeq());
            Instant now = Instant.now();
            boolean effectivelyMuted = isEffectivelyMuted(state, now);

            items.add(ConversationSummaryResponse.builder()
                    .id(conv.getId())
                    .type(conv.getType())
                    .name(name)
                    .avatar(avatar)
                    .lastMessage(lastMessageResponse)
                    .unreadCount(unreadCount)
                    .muted(effectivelyMuted)
                    .mutedUntil(effectivelyMuted ? state.getMutedUntil() : null)
                    .pinned(state.isPinned())
                    .archived(state.isArchived())
                    .myRole(state.getMyRole())
                    .lastMessageAt(state.getLastMessageAt() != null ? state.getLastMessageAt() : conv.getLastMessageAt())
                    .build());
        }

        return ConversationListResponse.builder()
                .items(items)
                .nextCursor(nextCursor)
                .hasNext(hasNext)
                .build();
    }

    @Override
    public ConversationDetailResponse getConversationDetail(String currentUserId, String conversationId) {
        Conversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        Participant currentParticipant = conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));

        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, conv, currentParticipant.getRole()));

        ConversationSettingsResponse settings = buildSettingsResponse(state, Instant.now());

        if (conv.getType() == ConversationType.DIRECT) {
            String otherUserId = conv.getParticipants().stream()
                    .map(Participant::getUserId)
                    .filter(uId -> !uId.equals(currentUserId))
                    .findFirst()
                    .orElse(null);

            OtherUserResponse otherUserDto = null;
            if (otherUserId != null) {
                User otherUser = userRepository.findById(otherUserId).orElse(null);
                if (otherUser != null) {
                    otherUserDto = OtherUserResponse.builder()
                            .id(otherUser.getId())
                            .displayName(otherUser.getDisplayName() != null ? otherUser.getDisplayName() : otherUser.getUsername())
                            .avatar(otherUser.getAvatar())
                            .online(presenceService.isOnline(otherUser.getId()))
                            .build();
                }
            }

            return ConversationDetailResponse.builder()
                    .id(conv.getId())
                    .type(ConversationType.DIRECT)
                    .otherUser(otherUserDto)
                    .memberCount(conv.getParticipants() != null ? (int) conv.getParticipants().stream().filter(p -> p.getLeftAt() == null).count() : 0)
                    .myRole(currentParticipant.getRole())
                    .settings(settings)
                    .lastReadSeq(state.getLastReadSeq())
                    .lastSeq(conv.getLastSeq() != null ? conv.getLastSeq() : 0L)
                    .createdAt(conv.getCreatedAt())
                    .build();
        } else {
            return ConversationDetailResponse.builder()
                    .id(conv.getId())
                    .type(ConversationType.GROUP)
                    .name(conv.getName())
                    .avatar(conv.getAvatar())
                    .description(conv.getDescription())
                    .addMemberPolicy(conv.getAddMemberPolicy())
                    .memberCount(conv.getParticipants() != null ? (int) conv.getParticipants().stream().filter(p -> p.getLeftAt() == null).count() : 0)
                    .myRole(currentParticipant.getRole())
                    .settings(settings)
                    .lastReadSeq(state.getLastReadSeq())
                    .lastSeq(conv.getLastSeq() != null ? conv.getLastSeq() : 0L)
                    .createdAt(conv.getCreatedAt())
                    .build();
        }
    }

    @Override
    public ConversationDetailResponse updateGroupConversation(String currentUserId, String conversationId, UpdateGroupConversationRequest request) {
        if (request == null || !request.hasUpdates()) {
            throw new AppException(ErrorCode.EMPTY_UPDATE_REQUEST);
        }

        Conversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        if (conv.getType() != ConversationType.GROUP) {
            throw new AppException(ErrorCode.DIRECT_CANNOT_BE_MODIFIED);
        }

        Participant currentParticipant = conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));

        if (currentParticipant.getRole() != ParticipantRole.OWNER && currentParticipant.getRole() != ParticipantRole.ADMIN) {
            throw new AppException(ErrorCode.FORBIDDEN_OPERATION);
        }

        StringBuilder changeDescription = new StringBuilder();

        if (request.getName() != null && !request.getName().trim().isEmpty()) {
            String trimmedName = request.getName().trim();
            if (trimmedName.length() > 100) {
                throw new AppException(ErrorCode.GROUP_NAME_INVALID);
            }
            if (!trimmedName.equals(conv.getName())) {
                changeDescription.append(String.format("Group name changed to '%s'. ", trimmedName));
                conv.setName(trimmedName);
            }
        }

        if (request.getAvatar() != null && !request.getAvatar().trim().isEmpty()) {
            conv.setAvatar(request.getAvatar().trim());
            changeDescription.append("Group avatar updated. ");
        }

        if (request.getDescription() != null) {
            conv.setDescription(request.getDescription().trim());
            changeDescription.append("Group description updated. ");
        }

        if (request.getAddMemberPolicy() != null && request.getAddMemberPolicy() != conv.getAddMemberPolicy()) {
            conv.setAddMemberPolicy(request.getAddMemberPolicy());
            changeDescription.append("Add member policy updated to ").append(request.getAddMemberPolicy()).append(". ");
        }

        Instant now = Instant.now();
        conv.setUpdatedAt(now);
        conv.setLastMessageAt(now);

        // Tạo SYSTEM Message thông báo sự thay đổi
        if (!changeDescription.isEmpty()) {
            long newSeq = (conv.getLastSeq() != null ? conv.getLastSeq() : 0L) + 1;
            conv.setLastSeq(newSeq);

            Message systemMessage = Message.builder()
                    .conversationId(conv.getId())
                    .senderId(currentUserId)
                    .clientMsgId("sys_" + UUID.randomUUID())
                    .seq(newSeq)
                    .type(MessageType.SYSTEM)
                    .content(changeDescription.toString().trim())
                    .createdAt(now)
                    .build();
            Message savedMsg = messageRepository.save(systemMessage);

            conv.setLastMessage(LastMessage.builder()
                    .messageId(savedMsg.getId())
                    .senderId(currentUserId)
                    .contentPreview(systemMessage.getContent())
                    .type(MessageType.SYSTEM)
                    .createdAt(now)
                    .build());
        }

        conv = conversationRepository.save(conv);

        // Đồng bộ cập nhật lastMessageAt trên toàn bộ user_conversation_states của nhóm
        List<UserConversationState> states = userConversationStateRepository.findByConversationId(conversationId);
        for (UserConversationState st : states) {
            st.setLastMessageAt(now);
            st.setUpdatedAt(now);
        }
        userConversationStateRepository.saveAll(states);

        ConversationDetailResponse detail = getConversationDetail(currentUserId, conversationId);
        try {
            chatWebSocketService.sendConversationEvent(conv, detail);
        } catch (Exception ex) {
            log.warn("Không thể gửi websocket event updateGroup: {}", ex.getMessage());
        }

        return detail;
    }

    @Override
    public DeleteConversationResponse deleteOrHideConversation(String currentUserId, String conversationId) {
        Conversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        Participant currentParticipant = conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));

        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, conv, currentParticipant.getRole()));

        Instant now = Instant.now();

        // 1. DIRECT: Chỉ ẩn phía tôi (hidden=true, ghi hiddenAtSeq); tự hiện lại khi có tin mới
        if (conv.getType() == ConversationType.DIRECT) {
            state.setHidden(true);
            state.setHiddenAtSeq(conv.getLastSeq());
            state.setHiddenAt(now);
            state.setUpdatedAt(now);
            userConversationStateRepository.save(state);

            log.info("Cuộc trò chuyện DIRECT [{}] đã được ẩn thành công đối với user [{}] tại seq [{}]",
                    conversationId, currentUserId, conv.getLastSeq());

            return DeleteConversationResponse.builder()
                    .conversationId(conversationId)
                    .type(ConversationType.DIRECT)
                    .action("HIDDEN")
                    .hidden(true)
                    .deleted(false)
                    .build();
        }

        // 2. GROUP:
        // OWNER = Giải tán nhóm (soft delete, deletedAt)
        // ADMIN / MEMBER = Chỉ ẩn phía mình
        if (currentParticipant.getRole() == ParticipantRole.OWNER) {
            // Giải tán nhóm (Soft delete)
            conv.setDeleted(true);
            conv.setDeletedAt(now);
            conv.setDeletedBy(currentUserId);
            conv.setUpdatedAt(now);
            conversationRepository.save(conv);

            // Ẩn trạng thái phòng đối với tất cả thành viên trong nhóm
            List<UserConversationState> allStates = userConversationStateRepository.findByConversationId(conversationId);
            for (UserConversationState st : allStates) {
                st.setHidden(true);
                st.setHiddenAtSeq(conv.getLastSeq());
                st.setHiddenAt(now);
                st.setUpdatedAt(now);
            }
            userConversationStateRepository.saveAll(allStates);

            // Phát event conversation.deleted tới các thành viên và ngắt room WebSocket
            log.info("Phát sự kiện conversation.deleted: Nhóm [{}] đã bị giải tán bởi OWNER [{}]. Yêu cầu ngắt room WebSocket.",
                    conversationId, currentUserId);

            DeleteConversationResponse disbandResponse = DeleteConversationResponse.builder()
                    .conversationId(conversationId)
                    .type(ConversationType.GROUP)
                    .action("DISBANDED")
                    .hidden(true)
                    .deleted(true)
                    .build();

            try {
                chatWebSocketService.sendConversationEvent(conv, disbandResponse);
            } catch (Exception ex) {
                log.warn("Không thể gửi websocket event giải tán nhóm: {}", ex.getMessage());
            }

            return disbandResponse;
        } else {
            // ADMIN / MEMBER: Chỉ ẩn phía mình
            state.setHidden(true);
            state.setHiddenAtSeq(conv.getLastSeq());
            state.setHiddenAt(now);
            state.setUpdatedAt(now);
            userConversationStateRepository.save(state);

            log.info("Thành viên [{}] (role: {}) đã ẩn nhóm chat [{}] phía mình tại seq [{}]",
                    currentUserId, currentParticipant.getRole(), conversationId, conv.getLastSeq());

            return DeleteConversationResponse.builder()
                    .conversationId(conversationId)
                    .type(ConversationType.GROUP)
                    .action("HIDDEN")
                    .hidden(true)
                    .deleted(conv.isDeleted())
                    .build();
        }
    }

    public static final int MAX_GROUP_MEMBERS = 100;
    public static final int MAX_PINNED_CONVERSATIONS = 5;

    @Override
    public AddMembersResponse addMembers(String currentUserId, String conversationId, AddMembersRequest request) {
        Conversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        if (conv.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        // 1. Chỉ áp dụng cho GROUP
        if (conv.getType() != ConversationType.GROUP) {
            throw new AppException(ErrorCode.NOT_A_GROUP);
        }

        // 2. Quyền: ADMIN/OWNER (cấu hình addMemberPolicy = ADMIN_ONLY | ALL_MEMBERS; mặc định ADMIN_ONLY)
        Participant currentParticipant = conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));

        AddMemberPolicy policy = conv.getAddMemberPolicy();
        if (policy == AddMemberPolicy.ADMIN_ONLY) {
            if (currentParticipant.getRole() != ParticipantRole.OWNER && currentParticipant.getRole() != ParticipantRole.ADMIN) {
                throw new AppException(ErrorCode.FORBIDDEN_OPERATION);
            }
        }

        // 3. Chuẩn hóa userIds
        List<String> rawUserIds = request.getUserIds();
        if (rawUserIds == null || rawUserIds.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        List<String> targetUserIds = rawUserIds.stream().distinct().toList();

        Map<String, Participant> participantMap = conv.getParticipants().stream()
                .collect(Collectors.toMap(Participant::getUserId, Function.identity(), (p1, p2) -> p1));

        List<String> userIdsToVerify = new ArrayList<>();
        List<SkippedMemberResponse> skipped = new ArrayList<>();

        for (String uid : targetUserIds) {
            Participant existing = participantMap.get(uid);
            if (existing != null && existing.getLeftAt() == null) {
                skipped.add(new SkippedMemberResponse(uid, "ALREADY_MEMBER"));
            } else {
                userIdsToVerify.add(uid);
            }
        }

        // Chặn user đã là thành viên -> 409 ALREADY_MEMBER (nếu chỉ thêm 1 người và người đó đã ở trong nhóm)
        if (targetUserIds.size() == 1 && !skipped.isEmpty() && userIdsToVerify.isEmpty()) {
            throw new AppException(ErrorCode.ALREADY_MEMBER);
        }

        // 4. Lấy thông tin user hợp lệ từ DB
        Map<String, User> userEntityMap = userRepository.findAllById(userIdsToVerify).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<User> validUsersToAdd = new ArrayList<>();
        for (String uid : userIdsToVerify) {
            User u = userEntityMap.get(uid);
            if (u == null) {
                skipped.add(new SkippedMemberResponse(uid, "USER_NOT_FOUND"));
            } else if (!u.isActive()) {
                skipped.add(new SkippedMemberResponse(uid, "USER_INACTIVE"));
            } else {
                validUsersToAdd.add(u);
            }
        }

        // 5. Kiểm tra giới hạn số thành viên của nhóm
        long currentActiveCount = conv.getParticipants().stream()
                .filter(p -> p.getLeftAt() == null)
                .count();

        if (currentActiveCount + validUsersToAdd.size() > MAX_GROUP_MEMBERS) {
            throw new AppException(ErrorCode.MEMBER_LIMIT_EXCEEDED);
        }

        List<ParticipantResponse> addedResponses = new ArrayList<>();
        Instant now = Instant.now();
        final String convId = conv.getId();

        if (!validUsersToAdd.isEmpty()) {
            List<UserConversationState> statesToSave = new ArrayList<>();

            for (User u : validUsersToAdd) {
                Participant p = participantMap.get(u.getId());
                if (p != null) {
                    // Cho phép thêm lại người đã rời (set leftAt = null, joinedAt mới)
                    p.setLeftAt(null);
                    p.setJoinedAt(now);
                    p.setRole(ParticipantRole.MEMBER);
                } else {
                    // Thêm mới thành viên
                    p = Participant.builder()
                            .userId(u.getId())
                            .role(ParticipantRole.MEMBER)
                            .joinedAt(now)
                            .leftAt(null)
                            .build();
                    conv.getParticipants().add(p);
                }

                // Cập nhật hoặc tạo mới UserConversationState
                UserConversationState state = userConversationStateRepository
                        .findByUserIdAndConversationId(u.getId(), convId)
                        .orElseGet(() -> UserConversationState.builder()
                                .userId(u.getId())
                                .conversationId(convId)
                                .pinned(false)
                                .muted(false)
                                .archived(false)
                                .lastReadSeq(0L)
                                .build());

                state.setHidden(false);
                state.setHiddenAtSeq(null);
                state.setHiddenAt(null);
                state.setMyRole(ParticipantRole.MEMBER);
                state.setLastMessageAt(now);
                state.setUpdatedAt(now);
                statesToSave.add(state);

                addedResponses.add(ParticipantResponse.builder()
                        .userId(u.getId())
                        .username(u.getUsername())
                        .displayName(u.getDisplayName())
                        .avatar(u.getAvatar())
                        .role(ParticipantRole.MEMBER)
                        .joinedAt(now)
                        .build());
            }

            userConversationStateRepository.saveAll(statesToSave);

            // 6. Sinh SYSTEM message thông báo đã thêm thành viên
            User currentU = userRepository.findById(currentUserId).orElse(null);
            String adderName = currentU != null
                    ? (currentU.getDisplayName() != null && !currentU.getDisplayName().isBlank() ? currentU.getDisplayName() : currentU.getUsername())
                    : "Admin";

            String addedNames = validUsersToAdd.stream()
                    .map(u -> u.getDisplayName() != null && !u.getDisplayName().isBlank() ? u.getDisplayName() : u.getUsername())
                    .collect(Collectors.joining(", "));

            String sysContent = adderName + " đã thêm " + addedNames + " vào nhóm";

            long newSeq = (conv.getLastSeq() != null ? conv.getLastSeq() : 0L) + 1;
            conv.setLastSeq(newSeq);
            conv.setLastMessageAt(now);
            conv.setUpdatedAt(now);

            Message systemMessage = Message.builder()
                    .conversationId(conv.getId())
                    .senderId(currentUserId)
                    .clientMsgId("sys_" + UUID.randomUUID())
                    .seq(newSeq)
                    .type(MessageType.SYSTEM)
                    .content(sysContent)
                    .createdAt(now)
                    .build();
            Message savedSysMsg = messageRepository.save(systemMessage);

            conv.setLastMessage(LastMessage.builder()
                    .messageId(savedSysMsg.getId())
                    .senderId(currentUserId)
                    .contentPreview(sysContent)
                    .type(MessageType.SYSTEM)
                    .createdAt(now)
                    .build());

            conv = conversationRepository.save(conv);

            // Cập nhật lastMessageAt trên toàn bộ user_conversation_states của nhóm
            List<UserConversationState> allStates = userConversationStateRepository.findByConversationId(conv.getId());
            for (UserConversationState st : allStates) {
                st.setLastMessageAt(now);
                st.setUpdatedAt(now);
            }
            userConversationStateRepository.saveAll(allStates);

            // 7. Phát WebSocket event member.added
            int totalActive = (int) conv.getParticipants().stream().filter(p -> p.getLeftAt() == null).count();
            MemberAddedEventPayload eventPayload = MemberAddedEventPayload.builder()
                    .event("member.added")
                    .type("MEMBER_ADDED")
                    .conversationId(conv.getId())
                    .addedBy(currentUserId)
                    .added(addedResponses)
                    .totalMembers(totalActive)
                    .timestamp(now)
                    .build();

            try {
                chatWebSocketService.sendMemberAddedEvent(conv, eventPayload);
            } catch (Exception ex) {
                log.warn("Không thể gửi websocket event member.added: {}", ex.getMessage());
            }

            try {
                MessageResponse sysMsgPayload = messageMapper != null ? messageMapper.toMessageResponse(savedSysMsg) : null;
                chatWebSocketService.sendNewMessageEvent(conv, sysMsgPayload != null ? sysMsgPayload : savedSysMsg);
            } catch (Exception ex) {
                log.warn("Không thể gửi system message qua websocket: {}", ex.getMessage());
            }
        }

        int totalMembers = (int) conv.getParticipants().stream().filter(p -> p.getLeftAt() == null).count();

        return AddMembersResponse.builder()
                .added(addedResponses)
                .skipped(skipped)
                .totalMembers(totalMembers)
                .build();
    }

    @Override
    public ConversationMemberListResponse getConversationMembers(
            String currentUserId, String conversationId, String cursorStr, int limit, String query) {
        Conversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));

        if (conv.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }

        // 1. Chỉ thành viên active trong cuộc trò chuyện mới được xem danh sách thành viên
        boolean isMember = conv.getParticipants() != null && conv.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(currentUserId) && p.getLeftAt() == null);
        if (!isMember) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        // 2. Giải mã cursor (nếu truyền và sai định dạng -> 400 INVALID_CURSOR)
        MemberCursor cursor = MemberCursor.fromBase64(cursorStr);
        int safeLimit = (limit <= 0 || limit > 100) ? 20 : limit;

        // 3. Lọc các thành viên đang hoạt động (leftAt == null) và sắp xếp:
        //    OWNER -> ADMIN -> MEMBER, sau đó theo joinedAt ASC, cuối cùng userId ASC
        Comparator<Participant> memberComparator = Comparator
                .comparingInt((Participant p) -> MemberCursor.getRolePriority(p.getRole()))
                .thenComparingLong(p -> MemberCursor.toMillis(p.getJoinedAt()))
                .thenComparing(Participant::getUserId, Comparator.nullsLast(String::compareTo));

        List<Participant> activeParticipants = (conv.getParticipants() == null
                ? Collections.<Participant>emptyList()
                : conv.getParticipants().stream()
                        .filter(p -> p.getLeftAt() == null)
                        .sorted(memberComparator)
                        .toList());

        String normalizedQuery = (query != null && !query.isBlank()) ? query.trim().toLowerCase() : null;

        List<Participant> filteredParticipants;
        Map<String, User> prefetchedUsers = null;

        if (normalizedQuery != null) {
            // Khi có từ khóa tìm kiếm, batch lookup toàn bộ active users 1 lần để tránh N+1
            Set<String> allActiveIds = activeParticipants.stream()
                    .map(Participant::getUserId)
                    .collect(Collectors.toSet());
            prefetchedUsers = allActiveIds.isEmpty()
                    ? Collections.emptyMap()
                    : userRepository.findAllById(allActiveIds).stream()
                            .collect(Collectors.toMap(User::getId, Function.identity()));

            final Map<String, User> lookupMap = prefetchedUsers;
            filteredParticipants = activeParticipants.stream()
                    .filter(p -> {
                        User u = lookupMap.get(p.getUserId());
                        if (u == null) return false;
                        String uname = u.getUsername() != null ? u.getUsername().toLowerCase() : "";
                        String dname = u.getDisplayName() != null ? u.getDisplayName().toLowerCase() : "";
                        return uname.contains(normalizedQuery) || dname.contains(normalizedQuery);
                    })
                    .toList();
        } else {
            filteredParticipants = activeParticipants;
        }

        int totalCount = filteredParticipants.size();

        // 4. Áp dụng Keyset Cursor Pagination
        List<Participant> afterCursor = cursor == null
                ? filteredParticipants
                : filteredParticipants.stream()
                        .filter(p -> isAfterMemberCursor(p, cursor))
                        .toList();

        boolean hasNext = afterCursor.size() > safeLimit;
        List<Participant> pageParticipants = hasNext ? afterCursor.subList(0, safeLimit) : afterCursor;

        if (pageParticipants.isEmpty()) {
            return ConversationMemberListResponse.builder()
                    .items(Collections.emptyList())
                    .nextCursor(null)
                    .hasNext(false)
                    .totalCount(totalCount)
                    .build();
        }

        // 5. Batch lookup user info cho các phần tử thuộc trang hiện tại (tránh N+1 query)
        Set<String> pageUserIds = pageParticipants.stream()
                .map(Participant::getUserId)
                .collect(Collectors.toSet());

        Map<String, User> pageUsersMap = prefetchedUsers != null
                ? prefetchedUsers
                : userRepository.findAllById(pageUserIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));

        // 6. Batch lấy trạng thái online từ PresenceService
        Map<String, Boolean> onlineMap = presenceService.getOnlineStatuses(pageUserIds);

        List<ConversationMemberResponse> items = pageParticipants.stream()
                .map(p -> {
                    User u = pageUsersMap.get(p.getUserId());
                    return ConversationMemberResponse.builder()
                            .userId(p.getUserId())
                            .username(u != null ? u.getUsername() : null)
                            .displayName(u != null ? (u.getDisplayName() != null && !u.getDisplayName().isBlank() ? u.getDisplayName() : u.getUsername()) : null)
                            .avatar(u != null ? u.getAvatar() : null)
                            .role(p.getRole())
                            .joinedAt(p.getJoinedAt())
                            .online(Boolean.TRUE.equals(onlineMap.get(p.getUserId())))
                            .build();
                })
                .toList();

        String nextCursor = null;
        if (hasNext && !pageParticipants.isEmpty()) {
            Participant last = pageParticipants.get(pageParticipants.size() - 1);
            nextCursor = MemberCursor.builder()
                    .rolePriority(MemberCursor.getRolePriority(last.getRole()))
                    .joinedAtMillis(MemberCursor.toMillis(last.getJoinedAt()))
                    .userId(last.getUserId())
                    .build()
                    .toBase64();
        }

        return ConversationMemberListResponse.builder()
                .items(items)
                .nextCursor(nextCursor)
                .hasNext(hasNext)
                .totalCount(totalCount)
                .build();
    }

    private boolean isAfterMemberCursor(Participant p, MemberCursor cursor) {
        int pRole = MemberCursor.getRolePriority(p.getRole());
        if (pRole != cursor.getRolePriority()) {
            return pRole > cursor.getRolePriority();
        }
        long pJoined = MemberCursor.toMillis(p.getJoinedAt());
        if (pJoined != cursor.getJoinedAtMillis()) {
            return pJoined > cursor.getJoinedAtMillis();
        }
        String pUid = p.getUserId() != null ? p.getUserId() : "";
        return pUid.compareTo(cursor.getUserId()) > 0;
    }

    private UserConversationState createDefaultState(String userId, Conversation conv, ParticipantRole role) {
        UserConversationState newState = UserConversationState.builder()
                .userId(userId)
                .conversationId(conv.getId())
                .pinned(false)
                .muted(false)
                .archived(false)
                .hidden(false)
                .lastReadSeq(0L)
                .myRole(role)
                .lastMessageAt(conv.getLastMessageAt() != null ? conv.getLastMessageAt() : conv.getUpdatedAt())
                .updatedAt(Instant.now())
                .build();
        return userConversationStateRepository.save(newState);
    }

    /**
     * Map Entity sang Response DTO kèm thông tin chi tiết của các participants.
     */
    private ConversationResponse toConversationResponse(Conversation conversation) {
        List<Participant> activeParticipants = conversation.getParticipants().stream()
                .filter(p -> p.getLeftAt() == null)
                .toList();

        Set<String> userIds = activeParticipants.stream()
                .map(Participant::getUserId)
                .collect(Collectors.toSet());

        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<ParticipantResponse> participantResponses = activeParticipants.stream()
                .map(p -> {
                    User u = userMap.get(p.getUserId());
                    return ParticipantResponse.builder()
                            .userId(p.getUserId())
                            .username(u != null ? u.getUsername() : null)
                            .displayName(u != null ? u.getDisplayName() : null)
                            .avatar(u != null ? u.getAvatar() : null)
                            .role(p.getRole())
                            .joinedAt(p.getJoinedAt())
                            .build();
                })
                .toList();

        return ConversationResponse.builder()
                .id(conversation.getId())
                .type(conversation.getType())
                .name(conversation.getName())
                .avatar(conversation.getAvatar())
                .createdBy(conversation.getCreatedBy())
                .participants(participantResponses)
                .lastMessage(conversation.getLastMessage())
                .createdAt(conversation.getCreatedAt())
                .updatedAt(conversation.getUpdatedAt())
                .build();
    }

    @Override
    @Transactional
    public RemoveMemberResponse removeMember(String currentUserId, String conversationId, String targetUserId) {
        Conversation conv = findActiveConversation(conversationId);
        requireGroupConversation(conv);

        if (currentUserId.equals(targetUserId)) {
            throw new AppException(ErrorCode.CANNOT_REMOVE_SELF);
        }

        Participant caller = requireActiveParticipant(conv, currentUserId);
        Participant target = conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(targetUserId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.TARGET_NOT_MEMBER));

        if (!canRemoveMember(caller.getRole(), target.getRole())) {
            throw new AppException(ErrorCode.FORBIDDEN_OPERATION);
        }

        Instant now = Instant.now();
        target.setLeftAt(now);

        String actorName = resolveDisplayName(currentUserId, "Quản trị viên");
        String targetName = resolveDisplayName(targetUserId, targetUserId);
        String sysContent = actorName + " đã xóa " + targetName + " khỏi nhóm";

        conv = saveSystemMessageAndSyncStates(conv, currentUserId, sysContent, now);

        int totalMembers = (int) conv.getParticipants().stream()
                .filter(p -> p.getLeftAt() == null)
                .count();

        MemberRemovedEventPayload payload = MemberRemovedEventPayload.builder()
                .event("member.removed")
                .type("MEMBER_REMOVED")
                .conversationId(conv.getId())
                .removedUserId(targetUserId)
                .removedBy(currentUserId)
                .reason("REMOVED")
                .totalMembers(totalMembers)
                .timestamp(now)
                .build();

        try {
            chatWebSocketService.sendMemberRemovedEvent(conv, targetUserId, payload);
        } catch (Exception ex) {
            log.warn("Không thể gửi websocket event member.removed: {}", ex.getMessage());
        }

        return RemoveMemberResponse.builder()
                .conversationId(conv.getId())
                .removedUserId(targetUserId)
                .totalMembers(totalMembers)
                .leftAt(now)
                .build();
    }

    @Override
    @Transactional
    public UpdateMemberRoleResponse updateMemberRole(
            String currentUserId,
            String conversationId,
            String targetUserId,
            UpdateMemberRoleRequest request) {
        Conversation conv = findActiveConversation(conversationId);
        requireGroupConversation(conv);

        if (currentUserId.equals(targetUserId)) {
            throw new AppException(ErrorCode.CANNOT_CHANGE_OWN_ROLE);
        }

        Participant caller = requireActiveParticipant(conv, currentUserId);
        Participant target = conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(targetUserId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.TARGET_NOT_MEMBER));

        ParticipantRole newRole = request.getRole();
        if (!canUpdateRole(caller.getRole(), target.getRole(), newRole)) {
            throw new AppException(ErrorCode.FORBIDDEN_OPERATION);
        }

        Instant now = Instant.now();
        String actorName = resolveDisplayName(currentUserId, "Quản trị viên");
        String targetName = resolveDisplayName(targetUserId, targetUserId);

        String previousOwnerId = null;
        ParticipantRole previousOwnerRole = null;
        String sysContent = null;

        if (newRole == ParticipantRole.OWNER) {
            target.setRole(ParticipantRole.OWNER);
            caller.setRole(ParticipantRole.ADMIN);
            previousOwnerId = currentUserId;
            previousOwnerRole = ParticipantRole.ADMIN;
            updateStateRole(currentUserId, conv, ParticipantRole.ADMIN, now);
            updateStateRole(targetUserId, conv, ParticipantRole.OWNER, now);
            sysContent = actorName + " đã chuyển quyền chủ nhóm cho " + targetName;
        } else if (target.getRole() != newRole) {
            target.setRole(newRole);
            updateStateRole(targetUserId, conv, newRole, now);
            String roleLabel = newRole == ParticipantRole.ADMIN ? "Quản trị viên" : "Thành viên";
            sysContent = actorName + " đã đổi vai trò của " + targetName + " thành " + roleLabel;
        }

        if (sysContent != null) {
            conv = saveSystemMessageAndSyncStates(conv, currentUserId, sysContent, now);
        } else {
            conv.setUpdatedAt(now);
            conv = conversationRepository.save(conv);
        }

        MemberUpdatedEventPayload payload = MemberUpdatedEventPayload.builder()
                .event("member.updated")
                .type("MEMBER_UPDATED")
                .conversationId(conv.getId())
                .userId(targetUserId)
                .role(newRole)
                .previousOwnerId(previousOwnerId)
                .previousOwnerRole(previousOwnerRole)
                .updatedBy(currentUserId)
                .timestamp(now)
                .build();

        try {
            chatWebSocketService.sendMemberUpdatedEvent(conv, payload);
        } catch (Exception ex) {
            log.warn("Không thể gửi websocket event member.updated: {}", ex.getMessage());
        }

        return UpdateMemberRoleResponse.builder()
                .conversationId(conv.getId())
                .userId(targetUserId)
                .role(newRole)
                .previousOwnerId(previousOwnerId)
                .previousOwnerRole(previousOwnerRole)
                .updatedAt(now)
                .build();
    }

    @Override
    @Transactional
    public LeaveGroupResponse leaveGroup(String currentUserId, String conversationId, LeaveGroupRequest request) {
        Conversation conv = findActiveConversation(conversationId);
        requireGroupConversation(conv);

        Participant caller = requireActiveParticipant(conv, currentUserId);
        Instant now = Instant.now();

        List<Participant> otherActiveMembers = conv.getParticipants().stream()
                .filter(p -> p.getLeftAt() == null && !p.getUserId().equals(currentUserId))
                .toList();

        if (otherActiveMembers.isEmpty()) {
            caller.setLeftAt(now);
            conv.setDeleted(true);
            conv.setDeletedAt(now);
            conv.setDeletedBy(currentUserId);
            conv.setUpdatedAt(now);
            conversationRepository.save(conv);

            List<UserConversationState> allStates = userConversationStateRepository.findByConversationId(conversationId);
            for (UserConversationState st : allStates) {
                st.setHidden(true);
                st.setHiddenAtSeq(conv.getLastSeq());
                st.setHiddenAt(now);
                st.setUpdatedAt(now);
            }
            userConversationStateRepository.saveAll(allStates);

            MemberRemovedEventPayload payload = MemberRemovedEventPayload.builder()
                    .event("member.removed")
                    .type("MEMBER_REMOVED")
                    .conversationId(conv.getId())
                    .removedUserId(currentUserId)
                    .removedBy(currentUserId)
                    .reason("LEFT")
                    .totalMembers(0)
                    .timestamp(now)
                    .build();

            try {
                chatWebSocketService.sendMemberRemovedEvent(conv, currentUserId, payload);
            } catch (Exception ex) {
                log.warn("Không thể gửi websocket event leaveGroup (deleted): {}", ex.getMessage());
            }

            return LeaveGroupResponse.builder()
                    .conversationId(conv.getId())
                    .left(true)
                    .groupDeleted(true)
                    .remainingMembers(0)
                    .leftAt(now)
                    .build();
        }

        Participant newOwner = null;
        if (caller.getRole() == ParticipantRole.OWNER) {
            String requestedSuccessorId = request != null ? request.getNewOwnerId() : null;
            newOwner = resolveSuccessorOwner(otherActiveMembers, requestedSuccessorId);
            newOwner.setRole(ParticipantRole.OWNER);
            updateStateRole(newOwner.getUserId(), conv, ParticipantRole.OWNER, now);
        }

        caller.setLeftAt(now);

        final Conversation finalConv = conv;
        UserConversationState callerState = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, finalConv, caller.getRole()));
        callerState.setHidden(true);
        callerState.setHiddenAtSeq(conv.getLastSeq());
        callerState.setHiddenAt(now);
        callerState.setUpdatedAt(now);
        userConversationStateRepository.save(callerState);

        String actorName = resolveDisplayName(currentUserId, "Thành viên");
        String sysContent;
        if (newOwner != null) {
            String successorName = resolveDisplayName(newOwner.getUserId(), newOwner.getUserId());
            sysContent = actorName + " đã rời nhóm. " + successorName + " trở thành chủ nhóm";
        } else {
            sysContent = actorName + " đã rời nhóm";
        }

        conv = saveSystemMessageAndSyncStates(conv, currentUserId, sysContent, now);

        int remaining = (int) conv.getParticipants().stream()
                .filter(p -> p.getLeftAt() == null)
                .count();

        String newOwnerId = newOwner != null ? newOwner.getUserId() : null;
        MemberRemovedEventPayload removedPayload = MemberRemovedEventPayload.builder()
                .event("member.removed")
                .type("MEMBER_REMOVED")
                .conversationId(conv.getId())
                .removedUserId(currentUserId)
                .removedBy(currentUserId)
                .reason("LEFT")
                .newOwnerId(newOwnerId)
                .totalMembers(remaining)
                .timestamp(now)
                .build();

        try {
            chatWebSocketService.sendMemberRemovedEvent(conv, currentUserId, removedPayload);
        } catch (Exception ex) {
            log.warn("Không thể gửi websocket event member.removed khi rời nhóm: {}", ex.getMessage());
        }

        if (newOwner != null) {
            MemberUpdatedEventPayload updatedPayload = MemberUpdatedEventPayload.builder()
                    .event("member.updated")
                    .type("MEMBER_UPDATED")
                    .conversationId(conv.getId())
                    .userId(newOwner.getUserId())
                    .role(ParticipantRole.OWNER)
                    .previousOwnerId(currentUserId)
                    .updatedBy(currentUserId)
                    .timestamp(now)
                    .build();
            try {
                chatWebSocketService.sendMemberUpdatedEvent(conv, updatedPayload);
            } catch (Exception ex) {
                log.warn("Không thể gửi websocket event member.updated khi chuyển chủ nhóm: {}", ex.getMessage());
            }
        }

        return LeaveGroupResponse.builder()
                .conversationId(conv.getId())
                .left(true)
                .groupDeleted(false)
                .newOwnerId(newOwnerId)
                .remainingMembers(remaining)
                .leftAt(now)
                .build();
    }

    @Override
    public MarkReadResponse markAsRead(String currentUserId, String conversationId, MarkReadRequest request) {
        Conversation conv = findActiveConversation(conversationId);
        Participant participant = requireAnyParticipant(conv, currentUserId);

        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, conv, participant.getRole()));

        long convLastSeq = conv.getLastSeq() != null ? conv.getLastSeq() : 0L;
        long targetSeq = (request != null && request.getUpToSeq() != null)
                ? Math.max(0L, Math.min(request.getUpToSeq(), convLastSeq))
                : convLastSeq;

        long newLastReadSeq = Math.max(state.getLastReadSeq(), targetSeq);
        Instant now = Instant.now();
        state.setLastReadSeq(newLastReadSeq);
        state.setUpdatedAt(now);
        userConversationStateRepository.save(state);

        long unreadCount = Math.max(0L, convLastSeq - newLastReadSeq);

        MessageReadEventPayload payload = MessageReadEventPayload.builder()
                .event("message.read")
                .type("MESSAGE_READ")
                .conversationId(conv.getId())
                .userId(currentUserId)
                .lastReadSeq(newLastReadSeq)
                .unreadCount(unreadCount)
                .timestamp(now)
                .build();

        try {
            chatWebSocketService.sendConversationEvent(conv, payload);
        } catch (Exception ex) {
            log.warn("Không thể gửi websocket event message.read: {}", ex.getMessage());
        }

        return MarkReadResponse.builder()
                .conversationId(conv.getId())
                .lastReadSeq(newLastReadSeq)
                .unreadCount(unreadCount)
                .build();
    }

    @Override
    public ConversationSettingsResponse muteConversation(
            String currentUserId,
            String conversationId,
            MuteConversationRequest request) {
        Conversation conv = findActiveConversation(conversationId);
        Participant participant = requireAnyParticipant(conv, currentUserId);

        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, conv, participant.getRole()));

        Instant now = Instant.now();
        boolean muted = Boolean.TRUE.equals(request.getMuted());
        state.setMuted(muted);
        state.setMutedUntil(muted ? request.getMutedUntil() : null);
        state.setUpdatedAt(now);
        state = userConversationStateRepository.save(state);

        return buildSettingsResponse(state, now);
    }

    @Override
    public ConversationSettingsResponse pinConversation(
            String currentUserId,
            String conversationId,
            PinConversationRequest request) {
        Conversation conv = findActiveConversation(conversationId);
        Participant participant = requireAnyParticipant(conv, currentUserId);

        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, conv, participant.getRole()));

        boolean pinned = Boolean.TRUE.equals(request.getPinned());
        if (pinned && !state.isPinned()) {
            long pinnedCount = userConversationStateRepository.countByUserIdAndPinnedTrueAndHiddenFalse(currentUserId);
            if (pinnedCount >= MAX_PINNED_CONVERSATIONS) {
                throw new AppException(ErrorCode.PIN_LIMIT);
            }
        }

        Instant now = Instant.now();
        state.setPinned(pinned);
        state.setUpdatedAt(now);
        state = userConversationStateRepository.save(state);

        return buildSettingsResponse(state, now);
    }

    @Override
    public ConversationSettingsResponse archiveConversation(
            String currentUserId,
            String conversationId,
            ArchiveConversationRequest request) {
        Conversation conv = findActiveConversation(conversationId);
        Participant participant = requireAnyParticipant(conv, currentUserId);

        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(currentUserId, conversationId)
                .orElseGet(() -> createDefaultState(currentUserId, conv, participant.getRole()));

        Instant now = Instant.now();
        state.setArchived(Boolean.TRUE.equals(request.getArchived()));
        state.setUpdatedAt(now);
        state = userConversationStateRepository.save(state);

        return buildSettingsResponse(state, now);
    }

    private Conversation findActiveConversation(String conversationId) {
        Conversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (conv.isDeleted()) {
            throw new AppException(ErrorCode.CONVERSATION_NOT_FOUND);
        }
        return conv;
    }

    private void requireGroupConversation(Conversation conv) {
        if (conv.getType() != ConversationType.GROUP) {
            throw new AppException(ErrorCode.NOT_A_GROUP);
        }
    }

    private Participant requireActiveParticipant(Conversation conv, String userId) {
        return conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(userId) && p.getLeftAt() == null)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    private Participant requireAnyParticipant(Conversation conv, String userId) {
        return conv.getParticipants().stream()
                .filter(p -> p.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    private boolean canRemoveMember(ParticipantRole callerRole, ParticipantRole targetRole) {
        if (targetRole == ParticipantRole.OWNER) {
            return false;
        }
        if (callerRole == ParticipantRole.OWNER) {
            return true;
        }
        return callerRole == ParticipantRole.ADMIN && targetRole == ParticipantRole.MEMBER;
    }

    private boolean canUpdateRole(ParticipantRole callerRole, ParticipantRole targetRole, ParticipantRole newRole) {
        if (callerRole == ParticipantRole.OWNER) {
            return targetRole != ParticipantRole.OWNER;
        }
        if (callerRole == ParticipantRole.ADMIN) {
            return targetRole == ParticipantRole.MEMBER && newRole == ParticipantRole.ADMIN;
        }
        return false;
    }

    private Participant resolveSuccessorOwner(List<Participant> otherActiveMembers, String requestedSuccessorId) {
        if (StringUtils.hasText(requestedSuccessorId)) {
            return otherActiveMembers.stream()
                    .filter(p -> p.getUserId().equals(requestedSuccessorId.trim()))
                    .findFirst()
                    .orElseThrow(() -> new AppException(ErrorCode.TARGET_NOT_MEMBER));
        }

        Comparator<Participant> byJoinedAt = Comparator.comparing(
                p -> p.getJoinedAt() != null ? p.getJoinedAt() : Instant.EPOCH);

        return otherActiveMembers.stream()
                .filter(p -> p.getRole() == ParticipantRole.ADMIN)
                .min(byJoinedAt)
                .orElseGet(() -> otherActiveMembers.stream()
                        .min(byJoinedAt)
                        .orElse(otherActiveMembers.get(0)));
    }

    private void updateStateRole(String userId, Conversation conv, ParticipantRole role, Instant now) {
        UserConversationState state = userConversationStateRepository
                .findByUserIdAndConversationId(userId, conv.getId())
                .orElseGet(() -> createDefaultState(userId, conv, role));
        state.setMyRole(role);
        state.setUpdatedAt(now);
        userConversationStateRepository.save(state);
    }

    private String resolveDisplayName(String userId, String fallback) {
        return userRepository.findById(userId)
                .map(u -> StringUtils.hasText(u.getDisplayName()) ? u.getDisplayName() : u.getUsername())
                .orElse(fallback);
    }

    private Conversation saveSystemMessageAndSyncStates(
            Conversation conv,
            String actorId,
            String sysContent,
            Instant now) {
        long newSeq = (conv.getLastSeq() != null ? conv.getLastSeq() : 0L) + 1;
        conv.setLastSeq(newSeq);
        conv.setLastMessageAt(now);
        conv.setUpdatedAt(now);

        Message systemMessage = Message.builder()
                .conversationId(conv.getId())
                .senderId(actorId)
                .clientMsgId("sys_" + UUID.randomUUID())
                .seq(newSeq)
                .type(MessageType.SYSTEM)
                .content(sysContent)
                .createdAt(now)
                .build();
        Message savedSysMsg = messageRepository.save(systemMessage);

        conv.setLastMessage(LastMessage.builder()
                .messageId(savedSysMsg.getId())
                .senderId(actorId)
                .contentPreview(sysContent)
                .type(MessageType.SYSTEM)
                .createdAt(now)
                .build());

        conv = conversationRepository.save(conv);

        List<UserConversationState> allStates = userConversationStateRepository.findByConversationId(conv.getId());
        for (UserConversationState st : allStates) {
            if (!st.isHidden()) {
                st.setLastMessageAt(now);
                st.setUpdatedAt(now);
            }
        }
        userConversationStateRepository.saveAll(allStates);

        try {
            MessageResponse sysMsgPayload = messageMapper != null ? messageMapper.toMessageResponse(savedSysMsg) : null;
            chatWebSocketService.sendNewMessageEvent(conv, sysMsgPayload != null ? sysMsgPayload : savedSysMsg);
        } catch (Exception ex) {
            log.warn("Không thể gửi system message qua websocket: {}", ex.getMessage());
        }

        return conv;
    }

    private boolean isEffectivelyMuted(UserConversationState state, Instant now) {
        if (!state.isMuted()) {
            return false;
        }
        return state.getMutedUntil() == null || state.getMutedUntil().isAfter(now);
    }

    private ConversationSettingsResponse buildSettingsResponse(UserConversationState state, Instant now) {
        boolean muted = isEffectivelyMuted(state, now);
        return ConversationSettingsResponse.builder()
                .muted(muted)
                .mutedUntil(muted ? state.getMutedUntil() : null)
                .pinned(state.isPinned())
                .archived(state.isArchived())
                .build();
    }
}
