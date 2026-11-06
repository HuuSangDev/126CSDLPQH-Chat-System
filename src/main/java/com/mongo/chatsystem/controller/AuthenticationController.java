package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.dto.request.auth.IntrospectRequest;
import com.mongo.chatsystem.dto.request.auth.LoginRequest;
import com.mongo.chatsystem.dto.request.auth.LogoutRequest;
import com.mongo.chatsystem.dto.request.auth.RefreshTokenRequest;
import com.mongo.chatsystem.dto.response.ApiResponse;
import com.mongo.chatsystem.dto.response.auth.AuthenticationResponse;
import com.mongo.chatsystem.dto.response.auth.IntrospectResponse;
import com.mongo.chatsystem.service.AuthenticationService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthenticationController {

    private final AuthenticationService authenticationService;
    private static final long REFRESH_TOKEN_COOKIE_MAX_AGE = 7L * 24 * 60 * 60; // 7 ngày

    @PostMapping("/login")
    public ApiResponse<AuthenticationResponse> login(
            @RequestBody @Valid LoginRequest request,
            HttpServletResponse response
    ) {
        AuthenticationResponse result = authenticationService.login(request);
        setRefreshTokenCookie(response, result.getRefreshToken(), REFRESH_TOKEN_COOKIE_MAX_AGE);
        return ApiResponse.success("Login successful", result);
    }

    @PostMapping("/introspect")
    public ApiResponse<IntrospectResponse> introspect(@RequestBody @Valid IntrospectRequest request) {
        IntrospectResponse result = authenticationService.introspect(request);
        return ApiResponse.success("Token introspected successfully", result);
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthenticationResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            @CookieValue(name = "refreshToken", required = false) String cookieRefreshToken,
            HttpServletResponse response
    ) {
        if (request == null) {
            request = new RefreshTokenRequest();
        }
        if ((request.getRefreshToken() == null || request.getRefreshToken().isBlank()) && cookieRefreshToken != null) {
            request.setRefreshToken(cookieRefreshToken);
        }

        AuthenticationResponse result = authenticationService.refreshToken(request);
        setRefreshTokenCookie(response, result.getRefreshToken(), REFRESH_TOKEN_COOKIE_MAX_AGE);
        return ApiResponse.success("Token refreshed successfully", result);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestBody(required = false) LogoutRequest request,
            @CookieValue(name = "refreshToken", required = false) String cookieRefreshToken,
            HttpServletResponse response
    ) {
        if (request == null) {
            request = new LogoutRequest();
        }
        if ((request.getToken() == null || request.getToken().isBlank()) && cookieRefreshToken != null) {
            request.setToken(cookieRefreshToken);
        }

        authenticationService.logout(request);
        clearRefreshTokenCookie(response);
        return ApiResponse.success("Logout successful", null);
    }

    private void setRefreshTokenCookie(HttpServletResponse response, String refreshToken, long maxAgeSeconds) {
        if (refreshToken != null && response != null) {
            ResponseCookie cookie = ResponseCookie.from("refreshToken", refreshToken)
                    .httpOnly(true)
                    .secure(false)
                    .path("/")
                    .maxAge(maxAgeSeconds)
                    .sameSite("Lax")
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
    }

    private void clearRefreshTokenCookie(HttpServletResponse response) {
        if (response != null) {
            ResponseCookie cookie = ResponseCookie.from("refreshToken", "")
                    .httpOnly(true)
                    .secure(false)
                    .path("/")
                    .maxAge(0)
                    .sameSite("Lax")
                    .build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
    }
}
