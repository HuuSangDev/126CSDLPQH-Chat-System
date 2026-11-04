package com.mongo.chatsystem.service;

import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.user.UserCreationRequest;
import com.mongo.chatsystem.dto.request.user.UserUpdateRequest;
import com.mongo.chatsystem.dto.response.user.UserResponse;
import com.mongo.chatsystem.entity.User;
import com.mongo.chatsystem.entity.UserStatus;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.repository.UserRepository;
import com.mongo.chatsystem.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private SecurityUserProvider securityUserProvider;

    @InjectMocks
    private UserServiceImpl userService;

    private User sampleUser;
    private UserCreationRequest creationRequest;

    @BeforeEach
    void setUp() {
        sampleUser = User.builder()
                .id("64f1a2b3c4d5e6f7a8b9c0d1")
                .username("sang")
                .email("sang@gmail.com")
                .password("$2a$10$hashed_password")
                .displayName("Sang Le")
                .status(UserStatus.ACTIVE)
                .isActive(true)
                .roles(Set.of("ROLE_USER"))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        creationRequest = UserCreationRequest.builder()
                .username("sang")
                .email("sang@gmail.com")
                .password("password123")
                .displayName("Sang Le")
                .build();
    }

    @Test
    void register_validRequest_success() {
        when(userRepository.existsByUsername("sang")).thenReturn(false);
        when(userRepository.existsByEmail("sang@gmail.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("$2a$10$hashed_password");
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserResponse response = userService.register(creationRequest);

        assertNotNull(response);
        assertEquals("sang", response.getUsername());
        assertEquals("sang@gmail.com", response.getEmail());
        verify(userRepository).save(any(User.class));
    }

    @Test
    void register_usernameExisted_throwsAppException() {
        when(userRepository.existsByUsername("sang")).thenReturn(true);

        AppException exception = assertThrows(AppException.class, () -> userService.register(creationRequest));
        assertEquals(ErrorCode.USER_EXISTED, exception.getErrorCode());
    }

    @Test
    void register_emailExisted_throwsAppException() {
        when(userRepository.existsByUsername("sang")).thenReturn(false);
        when(userRepository.existsByEmail("sang@gmail.com")).thenReturn(true);

        AppException exception = assertThrows(AppException.class, () -> userService.register(creationRequest));
        assertEquals(ErrorCode.EMAIL_EXISTED, exception.getErrorCode());
    }

    @Test
    void getUserById_found_returnsUserResponse() {
        when(userRepository.findById("64f1a2b3c4d5e6f7a8b9c0d1")).thenReturn(Optional.of(sampleUser));

        UserResponse response = userService.getUserById("64f1a2b3c4d5e6f7a8b9c0d1");

        assertNotNull(response);
        assertEquals("sang", response.getUsername());
    }

    @Test
    void getUserById_notFound_throwsAppException() {
        when(userRepository.findById("invalid_id")).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class, () -> userService.getUserById("invalid_id"));
        assertEquals(ErrorCode.USER_NOT_EXISTED, exception.getErrorCode());
    }

    @Test
    void updateUser_validRequest_success() {
        UserUpdateRequest updateRequest = UserUpdateRequest.builder()
                .displayName("Sang Le Updated")
                .build();

        when(userRepository.findById("64f1a2b3c4d5e6f7a8b9c0d1")).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserResponse response = userService.updateUser("64f1a2b3c4d5e6f7a8b9c0d1", updateRequest);

        assertNotNull(response);
        verify(userRepository).save(any(User.class));
    }
}

