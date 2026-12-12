package com.mongo.chatsystem.configuration;

import com.mongo.chatsystem.service.AuthenticationService;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtChannelInterceptor implements ChannelInterceptor {

    private final AuthenticationService authenticationService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {

        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();

        // 1. QUAN TRỌNG: Bỏ qua frame heartbeat (ping/pong rỗng) tránh ngắt kết nối oan
        if (command == null) {
            return message;
        }

        // 2. Xác thực khi client bắt đầu STOMP connection
        if (StompCommand.CONNECT.equals(command)) {
            authenticate(accessor);
            return message;
        }

        // 3. Các frame tiếp theo (SUBSCRIBE, SEND...) phải thuộc về một user đã xác thực
        if (!StompCommand.DISCONNECT.equals(command)
                && accessor.getUser() == null) {
            log.warn("WebSocket frame [{}] bị từ chối do chưa xác thực", command);
            throw new IllegalArgumentException("Unauthenticated WebSocket connection");
        }

        // 4. Kiểm soát SUBSCRIBE: Ngăn client subscribe trực tiếp vào /topic/conversations/{id}
        // Toàn bộ client subscribe vào queue riêng: /user/queue/messages để tránh nghe trộm (IDOR)
        if (StompCommand.SUBSCRIBE.equals(command)) {
            validateSubscription(accessor);
        }

        return message;
    }

    private void validateSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null) {
            return;
        }

        // Chặn hoàn toàn việc subscribe trực tiếp vào topic conversation của nhóm/1-1
        if (destination.startsWith("/topic/conversations")) {
            String userId = accessor.getUser() != null ? accessor.getUser().getName() : "Unknown";
            log.warn("User [{}] cố tình subscribe trực tiếp vào [{}] - Thao tác bị chặn", userId, destination);
            throw new IllegalArgumentException("Direct conversation topic subscriptions are disabled. Please subscribe to /user/queue/messages");
        }
    }

    private void authenticate(StompHeaderAccessor accessor) {

        String authHeader = accessor.getFirstNativeHeader("Authorization");

        if (!StringUtils.hasText(authHeader)
                || !authHeader.startsWith("Bearer ")) {
            log.warn("WebSocket CONNECT thất bại: Thiếu hoặc sai định dạng Authorization header");
            throw new IllegalArgumentException("Missing WebSocket access token");
        }

        String token = authHeader.substring(7);

        try {
            SignedJWT signedJWT = authenticationService.verifyToken(token, false);

            String username = signedJWT.getJWTClaimsSet().getSubject();
            String userId = (String) signedJWT.getJWTClaimsSet().getClaim("userId");
            String scope = (String) signedJWT.getJWTClaimsSet().getClaim("scope");

            if (!StringUtils.hasText(userId)
                    || !StringUtils.hasText(username)) {
                throw new IllegalArgumentException("Invalid JWT claims");
            }

            List<SimpleGrantedAuthority> authorities =
                    StringUtils.hasText(scope)
                            ? Arrays.stream(scope.split(" "))
                              .map(SimpleGrantedAuthority::new)
                              .toList()
                            : Collections.emptyList();

            JwtUserDetails principal = new JwtUserDetails(userId, username, authorities);

            // Override getName() để trả về userId (MongoDB ObjectId) thay vì username/email,
            // giúp SimpMessagingTemplate.convertAndSendToUser(userId, ...) định tuyến chính xác tới session của user.
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            authorities
                    ) {
                        @Override
                        public String getName() {
                            return userId;
                        }
                    };

            // Gắn Authentication vào WebSocket session (Principal.getName() chính là userId)
            accessor.setUser(authentication);
            log.info("WebSocket user [{}] (id: {}) đã kết nối và xác thực thành công", username, userId);

        } catch (Exception e) {
            log.error("Xác thực WebSocket token thất bại: {}", e.getMessage());
            throw new IllegalArgumentException("Invalid WebSocket access token");
        }
    }
}
