package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.conversation.AddMembersRequest;
import com.mongo.chatsystem.dto.request.conversation.ArchiveConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.CreateConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.LeaveGroupRequest;
import com.mongo.chatsystem.dto.request.conversation.MarkReadRequest;
import com.mongo.chatsystem.dto.request.conversation.MuteConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.PinConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateGroupConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateMemberRoleRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.conversation.AddMembersResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationDetailResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationMemberListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSettingsResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.LeaveGroupResponse;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.conversation.RemoveMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.UpdateMemberRoleResponse;
import com.mongo.chatsystem.service.ConversationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/conversations")
@RequiredArgsConstructor
public class ConversationController {

    private final ConversationService conversationService;
    private final SecurityUserProvider securityUserProvider;

    /**
     * Tạo cuộc trò chuyện mới (DIRECT hoặc GROUP) hoặc trả về DIRECT conversation đã có (Idempotent).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ConversationResponse> createConversation(@RequestBody @Valid CreateConversationRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationResponse result = conversationService.createConversation(currentUserId, request);
        return ApiResponse.success("Conversation processed successfully", result);
    }

    /**
     * Lấy danh sách cuộc trò chuyện của user hiện tại với phân trang Cursor (Keyset Pagination)
     * Sort theo thứ tự ưu tiên: pinned DESC, lastMessageAt DESC, _id DESC
     */
    @GetMapping
    public ApiResponse<ConversationListResponse> getConversations(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "false") Boolean archived) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationListResponse result = conversationService.getConversations(currentUserId, cursor, limit, archived);
        return ApiResponse.success("Retrieved conversations successfully", result);
    }

    /**
     * Lấy thông tin chi tiết cuộc trò chuyện theo ID:
     * - Phân nhánh DIRECT: Trả về otherUser (displayName, avatar, online), không trả name/avatar ở ngoài.
     * - Phân nhánh GROUP: Trả về name, avatar, description, memberCount.
     */
    @GetMapping("/{conversationId}")
    public ApiResponse<ConversationDetailResponse> getConversationDetail(@PathVariable String conversationId) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationDetailResponse result = conversationService.getConversationDetail(currentUserId, conversationId);
        return ApiResponse.success("Retrieved conversation detail successfully", result);
    }

    /**
     * Cập nhật thông tin nhóm chat (GROUP). Chỉ áp dụng cho OWNER hoặc ADMIN.
     * Tự động sinh SYSTEM message ghi nhận sự thay đổi.
     */
    @PatchMapping("/{conversationId}")
    public ApiResponse<ConversationDetailResponse> updateGroupConversation(
            @PathVariable String conversationId,
            @RequestBody @Valid UpdateGroupConversationRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationDetailResponse result = conversationService.updateGroupConversation(currentUserId, conversationId, request);
        return ApiResponse.success("Group conversation updated successfully", result);
    }

    /**
     * Xóa hoặc ẩn cuộc trò chuyện (Idempotent):
     * - DIRECT: Chỉ ẩn phía tôi (hidden=true, ghi hiddenAtSeq); tự hiện lại khi có tin mới.
     * - GROUP: OWNER = giải tán nhóm (soft delete, deletedAt); ADMIN/MEMBER = chỉ ẩn phía mình.
     * - Không xóa dữ liệu tin nhắn vật lý.
     */
    @DeleteMapping("/{conversationId}")
    public ApiResponse<DeleteConversationResponse> deleteOrHideConversation(@PathVariable String conversationId) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        DeleteConversationResponse result = conversationService.deleteOrHideConversation(currentUserId, conversationId);
        return ApiResponse.success("Conversation processed successfully", result);
    }

    /**
     * [BE] POST /api/v1/conversations/{id}/members – Thêm thành viên vào nhóm (chỉ GROUP).
     * Body: userIds[] (hỗ trợ batch nhiều người).
     * Quyền: ADMIN/OWNER (cấu hình addMemberPolicy = ADMIN_ONLY | ALL_MEMBERS; mặc định ADMIN_ONLY).
     * Chặn user đã là thành viên -> 409 ALREADY_MEMBER (batch: trả added[] / skipped[]); cho phép thêm lại người đã rời.
     * Kiểm tra giới hạn số thành viên; sinh system message; phát member.added.
     */
    @PostMapping("/{conversationId}/members")
    public ApiResponse<AddMembersResponse> addMembers(
            @PathVariable String conversationId,
            @RequestBody @Valid AddMembersRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        AddMembersResponse result = conversationService.addMembers(currentUserId, conversationId, request);
        return ApiResponse.success("Members processed successfully", result);
    }

    /**
     * [BE] GET /api/v1/conversations/{id}/members – Danh sách thành viên
     * Chỉ thành viên được xem; phân trang cursor; sắp xếp OWNER -> ADMIN -> MEMBER rồi theo joinedAt.
     * Mỗi item: user info, role, joinedAt, trạng thái online (Presence); batch lookup user để tránh N+1.
     */
    @GetMapping("/{conversationId}/members")
    public ApiResponse<ConversationMemberListResponse> getConversationMembers(
            @PathVariable String conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String q) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationMemberListResponse result = conversationService.getConversationMembers(
                currentUserId, conversationId, cursor, limit, q);
        return ApiResponse.success("Retrieved conversation members successfully", result);
    }

    /**
     * [BE] DELETE /api/v1/conversations/{id}/members/{userId} – Xóa thành viên khỏi nhóm
     */
    @DeleteMapping("/{conversationId}/members/{userId}")
    public ApiResponse<RemoveMemberResponse> removeMember(
            @PathVariable String conversationId,
            @PathVariable String userId) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        RemoveMemberResponse result = conversationService.removeMember(currentUserId, conversationId, userId);
        return ApiResponse.success("Member removed successfully", result);
    }

    /**
     * [BE] PATCH /api/v1/conversations/{id}/members/{userId}/role – Thay đổi quyền / chuyển OWNER
     */
    @PatchMapping("/{conversationId}/members/{userId}/role")
    public ApiResponse<UpdateMemberRoleResponse> updateMemberRole(
            @PathVariable String conversationId,
            @PathVariable String userId,
            @RequestBody @Valid UpdateMemberRoleRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        UpdateMemberRoleResponse result = conversationService.updateMemberRole(currentUserId, conversationId, userId, request);
        return ApiResponse.success("Member role updated successfully", result);
    }

    /**
     * [BE] POST /api/v1/conversations/{id}/leave – User rời nhóm
     */
    @PostMapping("/{conversationId}/leave")
    public ApiResponse<LeaveGroupResponse> leaveGroup(
            @PathVariable String conversationId,
            @RequestBody(required = false) LeaveGroupRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        LeaveGroupResponse result = conversationService.leaveGroup(currentUserId, conversationId, request);
        return ApiResponse.success("Left group successfully", result);
    }

    /**
     * [BE] PATCH /api/v1/conversations/{id}/read – Đánh dấu hội thoại đã đọc
     */
    @PatchMapping("/{conversationId}/read")
    public ApiResponse<MarkReadResponse> markAsRead(
            @PathVariable String conversationId,
            @RequestBody(required = false) MarkReadRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        MarkReadResponse result = conversationService.markAsRead(currentUserId, conversationId, request);
        return ApiResponse.success("Conversation marked as read", result);
    }

    /**
     * [BE] PATCH /api/v1/conversations/{id}/mute – Bật/tắt thông báo hội thoại
     */
    @PatchMapping("/{conversationId}/mute")
    public ApiResponse<ConversationSettingsResponse> muteConversation(
            @PathVariable String conversationId,
            @RequestBody @Valid MuteConversationRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationSettingsResponse result = conversationService.muteConversation(currentUserId, conversationId, request);
        return ApiResponse.success("Conversation mute setting updated", result);
    }

    /**
     * [BE] PATCH /api/v1/conversations/{id}/pin – Ghim / bỏ ghim hội thoại
     */
    @PatchMapping("/{conversationId}/pin")
    public ApiResponse<ConversationSettingsResponse> pinConversation(
            @PathVariable String conversationId,
            @RequestBody @Valid PinConversationRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationSettingsResponse result = conversationService.pinConversation(currentUserId, conversationId, request);
        return ApiResponse.success("Conversation pin setting updated", result);
    }

    /**
     * [BE] PATCH /api/v1/conversations/{id}/archive – Lưu trữ / bỏ lưu trữ hội thoại
     */
    @PatchMapping("/{conversationId}/archive")
    public ApiResponse<ConversationSettingsResponse> archiveConversation(
            @PathVariable String conversationId,
            @RequestBody @Valid ArchiveConversationRequest request) {
        String currentUserId = securityUserProvider.getCurrentUserId();
        ConversationSettingsResponse result = conversationService.archiveConversation(currentUserId, conversationId, request);
        return ApiResponse.success("Conversation archive setting updated", result);
    }
}
