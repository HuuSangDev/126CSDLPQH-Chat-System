package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.conversation.AddMembersRequest;
import com.mongo.chatsystem.dto.request.conversation.CreateConversationRequest;
import com.mongo.chatsystem.dto.request.conversation.UpdateGroupConversationRequest;
import com.mongo.chatsystem.dto.response.conversation.AddMembersResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationDetailResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationListResponse;
import com.mongo.chatsystem.dto.response.conversation.ConversationResponse;
import com.mongo.chatsystem.dto.response.conversation.DeleteConversationResponse;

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
}
