package com.mongo.chatsystem.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongo.chatsystem.configuration.SecurityUserProvider;
import com.mongo.chatsystem.dto.request.user.UserCreationRequest;
import com.mongo.chatsystem.dto.response.user.UserResponse;
import com.mongo.chatsystem.entity.UserStatus;
import com.mongo.chatsystem.exception.GlobalExceptionHandler;
import com.mongo.chatsystem.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private UserService userService;

    @Mock
    private SecurityUserProvider securityUserProvider;

    @InjectMocks
    private UserController userController;

    private UserResponse sampleResponse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        sampleResponse = UserResponse.builder()
                .id("64f1a2b3c4d5e6f7a8b9c0d1")
                .username("sang")
                .email("sang@gmail.com")
                .displayName("Sang Le")
                .status(UserStatus.ACTIVE)
                .roles(Set.of("ROLE_USER"))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @Test
    void createUser_validRequest_returnsCreated() throws Exception {
        UserCreationRequest request = UserCreationRequest.builder()
                .username("sang")
                .email("sang@gmail.com")
                .password("password123")
                .displayName("Sang Le")
                .build();

        when(userService.register(any(UserCreationRequest.class))).thenReturn(sampleResponse);

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.username").value("sang"))
                .andExpect(jsonPath("$.result.email").value("sang@gmail.com"));
    }

    @Test
    void getUserById_found_returnsSuccess() throws Exception {
        when(userService.getUserById("64f1a2b3c4d5e6f7a8b9c0d1")).thenReturn(sampleResponse);

        mockMvc.perform(get("/api/v1/users/64f1a2b3c4d5e6f7a8b9c0d1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result.id").value("64f1a2b3c4d5e6f7a8b9c0d1"))
                .andExpect(jsonPath("$.result.username").value("sang"));
    }

    @Test
    void getAllUsers_returnsList() throws Exception {
        when(userService.getAllUsers()).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.result[0].username").value("sang"));
    }
}

