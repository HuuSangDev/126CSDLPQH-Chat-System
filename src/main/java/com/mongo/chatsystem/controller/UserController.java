package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.user.ChangePasswordRequest;
import com.mongo.chatsystem.dto.request.user.UserCreationRequest;
import com.mongo.chatsystem.dto.request.user.UserUpdateRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.user.UserResponse;
import com.mongo.chatsystem.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final SecurityUserProvider securityUserProvider;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserResponse> createUser(@RequestBody @Valid UserCreationRequest request) {
        UserResponse result = userService.register(request);
        return ApiResponse.success("User registered successfully", result);
    }

    @GetMapping("/my-info")
    public ApiResponse<UserResponse> getMyInfo() {
        UserResponse result = userService.getMyInfo();
        return ApiResponse.success("Retrieved personal info successfully", result);
    }
    
    @GetMapping("/{id}")
    public ApiResponse<UserResponse> getUserById(@PathVariable String id) {
        UserResponse result = userService.getUserById(id);
        return ApiResponse.success("Retrieved user successfully", result);
    }

    @GetMapping("/username/{username}")
    public ApiResponse<UserResponse> getUserByUsername(@PathVariable String username) {
        UserResponse result = userService.getUserByUsername(username);
        return ApiResponse.success("Retrieved user successfully", result);
    }

    @PutMapping("/{id}")
    public ApiResponse<UserResponse> updateUser(
            @PathVariable String id,
            @RequestBody @Valid UserUpdateRequest request) {
        UserResponse result = userService.updateUser(id, request);
        return ApiResponse.success("User updated successfully", result);
    }

    @PutMapping("/change-password")
    public ApiResponse<Void> changePassword(@RequestBody @Valid ChangePasswordRequest request) {
        userService.changePassword(request);
        return ApiResponse.success("Password changed successfully", null);
    }

    @GetMapping
    public ApiResponse<List<UserResponse>> getAllUsers() {
        List<UserResponse> result = userService.getAllUsers();
        return ApiResponse.success("Retrieved all users successfully", result);
    }
}
