package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.auth.LoginRequest;
import com.mongo.chatsystem.dto.response.auth.AuthenticationResponse;
import com.mongo.chatsystem.entity.User;
import com.mongo.chatsystem.entity.UserStatus;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.repository.InvalidatedTokenRepository;
import com.mongo.chatsystem.repository.UserRepository;
import com.mongo.chatsystem.service.impl.AuthenticationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private InvalidatedTokenRepository invalidatedTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthenticationServiceImpl authenticationService;

    private User sampleUser;
    private LoginRequest loginRequest;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authenticationService, "signerKey", "1234567890123456789012345678901234567890123456789012345678901234");
        ReflectionTestUtils.setField(authenticationService, "validDuration", 3600L);
        ReflectionTestUtils.setField(authenticationService, "refreshableDuration", 604800L);

        sampleUser = User.builder()
                .id("64f1a2b3c4d5e6f7a8b9c0d1")
                .username("sang")
                .email("sang@gmail.com")
                .password("$2a$10$hashed_password")
                .status(UserStatus.ACTIVE)
                .isActive(true)
                .roles(Set.of("ROLE_USER"))
                .build();

        loginRequest = LoginRequest.builder()
                .username("sang")
                .password("password123")
                .build();
    }

    @Test
    void login_validCredentials_success() {
        when(userRepository.findByUsername("sang")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("password123", "$2a$10$hashed_password")).thenReturn(true);

        AuthenticationResponse response = authenticationService.login(loginRequest);

        assertNotNull(response);
        assertTrue(response.isAuthenticated());
        assertNotNull(response.getAccessToken());
        assertNotNull(response.getRefreshToken());
        assertNotNull(response.getToken());
        assertNotNull(response.getExpiryTime());
    }

    @Test
    void login_userNotFound_throwsAppException() {
        when(userRepository.findByUsername("sang")).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class, () -> authenticationService.login(loginRequest));
        assertEquals(ErrorCode.USER_NOT_EXISTED, exception.getErrorCode());
    }

    @Test
    void login_wrongPassword_throwsAppException() {
        when(userRepository.findByUsername("sang")).thenReturn(Optional.of(sampleUser));
        when(passwordEncoder.matches("password123", "$2a$10$hashed_password")).thenReturn(false);

        AppException exception = assertThrows(AppException.class, () -> authenticationService.login(loginRequest));
        assertEquals(ErrorCode.PASSWORD_INCORRECT, exception.getErrorCode());
    }

    @Test
    void login_userInactive_throwsAppException() {
        sampleUser.setActive(false);
        when(userRepository.findByUsername("sang")).thenReturn(Optional.of(sampleUser));

        AppException exception = assertThrows(AppException.class, () -> authenticationService.login(loginRequest));
        assertEquals(ErrorCode.USER_INACTIVE, exception.getErrorCode());
    }
}

