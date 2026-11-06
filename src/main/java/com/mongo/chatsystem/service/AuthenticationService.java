package com.mongo.chatsystem.service;

import com.mongo.chatsystem.dto.request.auth.IntrospectRequest;
import com.mongo.chatsystem.dto.request.auth.LoginRequest;
import com.mongo.chatsystem.dto.request.auth.LogoutRequest;
import com.mongo.chatsystem.dto.request.auth.RefreshTokenRequest;
import com.mongo.chatsystem.dto.response.auth.AuthenticationResponse;
import com.mongo.chatsystem.dto.response.auth.IntrospectResponse;
import com.mongo.chatsystem.entity.User;
import com.nimbusds.jwt.SignedJWT;

public interface AuthenticationService {

    AuthenticationResponse login(LoginRequest request);

    IntrospectResponse introspect(IntrospectRequest request);

    void logout(LogoutRequest request);

    AuthenticationResponse refreshToken(RefreshTokenRequest request);

    String generateToken(User user);

    String generateRefreshToken(User user);

    SignedJWT verifyToken(String token, boolean isRefresh);
}
