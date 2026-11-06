package com.mongo.chatsystem.service.impl;

import com.mongo.chatsystem.dto.request.auth.IntrospectRequest;
import com.mongo.chatsystem.dto.request.auth.LoginRequest;
import com.mongo.chatsystem.dto.request.auth.LogoutRequest;
import com.mongo.chatsystem.dto.request.auth.RefreshTokenRequest;
import com.mongo.chatsystem.dto.response.auth.AuthenticationResponse;
import com.mongo.chatsystem.dto.response.auth.IntrospectResponse;
import com.mongo.chatsystem.entity.InvalidatedToken;
import com.mongo.chatsystem.entity.User;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import com.mongo.chatsystem.repository.InvalidatedTokenRepository;
import com.mongo.chatsystem.repository.UserRepository;
import com.mongo.chatsystem.service.AuthenticationService;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.StringJoiner;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationServiceImpl implements AuthenticationService {

    private final UserRepository userRepository;
    private final InvalidatedTokenRepository invalidatedTokenRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${jwt.signer-key}")
    private String signerKey;

    @Value("${jwt.valid-duration}")
    private long validDuration;

    @Value("${jwt.refreshable-duration}")
    private long refreshableDuration;

    @Override
    public AuthenticationResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .or(() -> userRepository.findByEmail(request.getUsername()))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!user.isActive()) {
            throw new AppException(ErrorCode.USER_INACTIVE);
        }

        boolean authenticated = passwordEncoder.matches(request.getPassword(), user.getPassword());
        if (!authenticated) {
            throw new AppException(ErrorCode.PASSWORD_INCORRECT);
        }

        String accessToken = generateToken(user);
        String refreshToken = generateRefreshToken(user);
        Date expiryTime = Date.from(Instant.now().plus(validDuration, ChronoUnit.SECONDS));

        return AuthenticationResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .authenticated(true)
                .expiryTime(expiryTime)
                .build();
    }

    @Override
    public IntrospectResponse introspect(IntrospectRequest request) {
        boolean isValid = true;
        try {
            verifyToken(request.getToken(), false);
        } catch (Exception e) {
            isValid = false;
        }

        return IntrospectResponse.builder()
                .valid(isValid)
                .build();
    }

    @Override
    public void logout(LogoutRequest request) {
        String tokenToRevoke = request != null ? request.getToken() : null;
        if (tokenToRevoke == null || tokenToRevoke.isBlank()) {
            return;
        }

        try {
            SignedJWT signToken = verifyToken(tokenToRevoke, false);
            String jit = signToken.getJWTClaimsSet().getJWTID();
            Date expiryTime = signToken.getJWTClaimsSet().getExpirationTime();

            if (jit != null) {
                InvalidatedToken invalidatedToken = InvalidatedToken.builder()
                        .id(jit)
                        .expiryTime(expiryTime != null ? expiryTime : new Date())
                        .build();

                invalidatedTokenRepository.save(invalidatedToken);
            }
        } catch (AppException | ParseException e) {
            log.warn("Token is invalid or already expired during logout: {}", e.getMessage());
        }
    }

    @Override
    public AuthenticationResponse refreshToken(RefreshTokenRequest request) {
        String tokenToVerify = request != null ? request.getEffectiveToken() : null;
        if (tokenToVerify == null || tokenToVerify.isBlank()) {
            throw new AppException(ErrorCode.INVALID_TOKEN);
        }

        try {
            SignedJWT signedJWT = verifyToken(tokenToVerify, true);

            Object tokenType = signedJWT.getJWTClaimsSet().getClaim("tokenType");
            if (tokenType != null && !"REFRESH_TOKEN".equals(tokenType.toString())) {
                log.warn("Token used for refresh is not a REFRESH_TOKEN: {}", tokenType);
                throw new AppException(ErrorCode.INVALID_TOKEN);
            }

            String jit = signedJWT.getJWTClaimsSet().getJWTID();
            Date expiryTime = signedJWT.getJWTClaimsSet().getExpirationTime();

            // Vô hiệu hóa refresh token cũ để chống tấn công Token Replay (Token Rotation)
            if (jit != null) {
                InvalidatedToken invalidatedToken = InvalidatedToken.builder()
                        .id(jit)
                        .expiryTime(expiryTime != null ? expiryTime : new Date())
                        .build();
                invalidatedTokenRepository.save(invalidatedToken);
            }

            String username = signedJWT.getJWTClaimsSet().getSubject();
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));

            if (!user.isActive()) {
                throw new AppException(ErrorCode.USER_INACTIVE);
            }

            // Sinh cặp token mới: accessToken mới và refreshToken mới
            String newAccessToken = generateToken(user);
            String newRefreshToken = generateRefreshToken(user);
            Date newExpiryTime = Date.from(Instant.now().plus(validDuration, ChronoUnit.SECONDS));

            return AuthenticationResponse.builder()
                    .accessToken(newAccessToken)
                    .refreshToken(newRefreshToken)
                    .authenticated(true)
                    .expiryTime(newExpiryTime)
                    .build();
        } catch (ParseException e) {
            throw new AppException(ErrorCode.INVALID_TOKEN);
        }
    }

    @Override
    public String generateToken(User user) {
        JWSHeader header = new JWSHeader(JWSAlgorithm.HS256);

        JWTClaimsSet jwtClaimsSet = new JWTClaimsSet.Builder()
                .subject(user.getUsername())
                .issuer("chatsystem.com")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plus(validDuration, ChronoUnit.SECONDS)))
                .jwtID(UUID.randomUUID().toString())
                .claim("userId", user.getId())
                .claim("email", user.getEmail())
                .claim("scope", buildScope(user))
                .claim("tokenType", "ACCESS_TOKEN")
                .build();

        try {
            JWSSigner signer = new MACSigner(signerKey.getBytes());
            SignedJWT signedJWT = new SignedJWT(header, jwtClaimsSet);
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (Exception e) {
            log.error("Error signing JWT access token", e);
            throw new RuntimeException("Could not create token", e);
        }
    }

    @Override
    public String generateRefreshToken(User user) {
        JWSHeader header = new JWSHeader(JWSAlgorithm.HS256);

        JWTClaimsSet jwtClaimsSet = new JWTClaimsSet.Builder()
                .subject(user.getUsername())
                .issuer("chatsystem.com")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plus(refreshableDuration, ChronoUnit.SECONDS)))
                .jwtID(UUID.randomUUID().toString())
                .claim("userId", user.getId())
                .claim("tokenType", "REFRESH_TOKEN")
                .build();

        try {
            JWSSigner signer = new MACSigner(signerKey.getBytes());
            SignedJWT signedJWT = new SignedJWT(header, jwtClaimsSet);
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (Exception e) {
            log.error("Error signing JWT refresh token", e);
            throw new RuntimeException("Could not create refresh token", e);
        }
    }

    @Override
    public SignedJWT verifyToken(String token, boolean isRefresh) {
        try {
            JWSVerifier verifier = new MACVerifier(signerKey.getBytes());
            SignedJWT signedJWT = SignedJWT.parse(token);

            boolean verified = signedJWT.verify(verifier);
            if (!verified) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }

            Date expirationTime = signedJWT.getJWTClaimsSet().getExpirationTime();
            if (expirationTime == null || expirationTime.before(new Date())) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }

            String jti = signedJWT.getJWTClaimsSet().getJWTID();
            if (jti != null && invalidatedTokenRepository.existsById(jti)) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }

            return signedJWT;
        } catch (ParseException | com.nimbusds.jose.JOSEException e) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
    }

    private String buildScope(User user) {
        StringJoiner stringJoiner = new StringJoiner(" ");
        if (user.getRoles() != null) {
            user.getRoles().forEach(role -> {
                if (role.startsWith("ROLE_")) {
                    stringJoiner.add(role);
                } else {
                    stringJoiner.add("ROLE_" + role);
                }
            });
        }
        return stringJoiner.toString();
    }
}

