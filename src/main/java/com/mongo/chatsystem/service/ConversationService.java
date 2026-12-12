package com.mongo.chatsystem.service;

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
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationSettingsResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.LeaveGroupResponse;
import com.mongo.chatsystem.dto.response.conversation.MarkReadResponse;
import com.mongo.chatsystem.dto.response.conversation.RemoveMemberResponse;
import com.mongo.chatsystem.dto.response.conversation.UpdateMemberRoleResponse;

import java.util.List;

public interface ConversationService {

    ConversationResponse createConversation(String currentUserId, CreateConversationRequest request);

    ConversationResponse getConversationById(String currentUserId, String conversationId);

    List<ConversationResponse> getMyConversations(String currentUserId);

    ConversationListResponse getConversations(String currentUserId, String cursor, int limit, Boolean archived);

    ConversationDetailResponse getConversationDetail(String currentUserId, String conversationId);

    ConversationDetailResponse updateGroupConversation(String currentUserId, String conversationId, UpdateGroupConversationRequest request);

    DeleteConversationResponse deleteOrHideConversation(String currentUserId, String conversationId);

    AddMembersResponse addMembers(String currentUserId, String conversationId, AddMembersRequest request);

    ConversationMemberListResponse getConversationMembers(String currentUserId, String conversationId, String cursor, int limit, String query);

    RemoveMemberResponse removeMember(String currentUserId, String conversationId, String targetUserId);

    UpdateMemberRoleResponse updateMemberRole(String currentUserId, String conversationId, String targetUserId, UpdateMemberRoleRequest request);

    LeaveGroupResponse leaveGroup(String currentUserId, String conversationId, LeaveGroupRequest request);

    MarkReadResponse markAsRead(String currentUserId, String conversationId, MarkReadRequest request);

    ConversationSettingsResponse muteConversation(String currentUserId, String conversationId, MuteConversationRequest request);

    ConversationSettingsResponse pinConversation(String currentUserId, String conversationId, PinConversationRequest request);

    ConversationSettingsResponse archiveConversation(String currentUserId, String conversationId, ArchiveConversationRequest request);
}
