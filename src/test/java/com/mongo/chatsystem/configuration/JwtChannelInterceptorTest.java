package com.mongo.chatsystem.configuration;

import com.mongo.chatsystem.service.AuthenticationService;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.security.Principal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtChannelInterceptorTest {

    @Mock
    private AuthenticationService authenticationService;

    @Mock
    private MessageChannel messageChannel;

    @InjectMocks
    private JwtChannelInterceptor jwtChannelInterceptor;

    @Test
    @DisplayName("STOMP CONNECT sets Principal.getName() to userId (not username) for convertAndSendToUser routing")
    void connectSetsPrincipalNameToUserId() throws Exception {
        SignedJWT signedJWT = mock(SignedJWT.class);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("sang_username")
                .claim("userId", "user_672_id")
                .claim("scope", "ROLE_USER")
                .build();

        when(signedJWT.getJWTClaimsSet()).thenReturn(claims);
        when(authenticationService.verifyToken("valid_jwt_token", false)).thenReturn(signedJWT);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer valid_jwt_token");
        accessor.setLeaveMutable(true);

        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        Message<?> result = jwtChannelInterceptor.preSend(msg, messageChannel);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        Principal principal = resultAccessor.getUser();
        assertNotNull(principal);
        assertEquals("user_672_id", principal.getName(), "Principal.getName() must equal userId for Spring /user/{userId}/queue/* routing");
    }

    @Test
    @DisplayName("STOMP SUBSCRIBE allows /user/queue/messages and blocks /topic/conversations/*")
    void subscribeValidation() {
        Principal userPrincipal = () -> "user_672_id";

        StompHeaderAccessor allowedAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        allowedAccessor.setUser(userPrincipal);
        allowedAccessor.setDestination("/user/queue/messages");
        Message<?> allowedMsg = MessageBuilder.createMessage(new byte[0], allowedAccessor.getMessageHeaders());

        assertNotNull(jwtChannelInterceptor.preSend(allowedMsg, messageChannel));

        StompHeaderAccessor blockedAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        blockedAccessor.setUser(userPrincipal);
        blockedAccessor.setDestination("/topic/conversations/conv_1");
        Message<?> blockedMsg = MessageBuilder.createMessage(new byte[0], blockedAccessor.getMessageHeaders());

        assertThrows(IllegalArgumentException.class, () -> jwtChannelInterceptor.preSend(blockedMsg, messageChannel));
    }
}
