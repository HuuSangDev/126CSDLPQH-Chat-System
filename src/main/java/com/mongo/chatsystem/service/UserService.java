package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.user.ChangePasswordRequest;
import com.mongo.chatsystem.dto.request.user.UserCreationRequest;
import com.mongo.chatsystem.dto.request.user.UserUpdateRequest;
import com.mongo.chatsystem.dto.response.user.UserResponse;

import java.util.List;

public interface UserService {

    UserResponse register(UserCreationRequest request);

    UserResponse getMyInfo();

    UserResponse getUserById(String id);

    UserResponse getUserByUsername(String username);

    UserResponse updateUser(String id, UserUpdateRequest request);

    void changePassword(ChangePasswordRequest request);

    List<UserResponse> getAllUsers();
}
