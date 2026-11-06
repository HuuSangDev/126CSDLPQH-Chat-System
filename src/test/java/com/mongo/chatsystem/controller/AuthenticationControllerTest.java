package com.mongo.chatsystem.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongo.chatsystem.dto.request.auth.LoginRequest;
import com.mongo.chatsystem.dto.response.auth.AuthenticationResponse;
import com.mongo.chatsystem.exception.GlobalExceptionHandler;
import com.mongo.chatsystem.service.AuthenticationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Date;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthenticationControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private AuthenticationService authenticationService;

    @InjectMocks
    private AuthenticationController authenticationController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(authenticationController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void login_validCredentials_returnsSuccess() throws Exception {
        LoginRequest request = LoginRequest.builder()
                .username("sang")
                .password("password123")
                .build();

        AuthenticationResponse response = AuthenticationResponse.builder()
                .accessToken("mock_access_token")
                .refreshToken("mock_refresh_token")
                .authenticated(true)
                .expiryTime(new Date())
                .build();

        when(authenticationService.login(any(LoginRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.authenticated").value(true))
                .andExpect(jsonPath("$.result.accessToken").value("mock_access_token"))
                .andExpect(jsonPath("$.result.refreshToken").value("mock_refresh_token"));
    }

    @Test
    void login_emptyUsername_returnsBadRequest() throws Exception {
        LoginRequest request = LoginRequest.builder()
                .username("")
                .password("password123")
                .build();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}

