package com.ord.ordsystem.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("WebSocketSecurityConfig — STOMP JWT authentication tests")
class WebSocketSecurityConfigTest {

    @Mock JwtTokenProvider tokenProvider;
    @Mock MessageChannel channel;

    private WebSocketSecurityConfig interceptor;

    @BeforeEach
    void setup() {
        interceptor = new WebSocketSecurityConfig(tokenProvider);
    }

    @Test
    @DisplayName("CONNECT with valid Bearer JWT authenticates session")
    void connect_validJwt_setsPrincipal() {
        UUID userId = UUID.randomUUID();
        Claims claims = mock(Claims.class);
        when(tokenProvider.parseAndValidate("valid.jwt")).thenReturn(claims);
        when(tokenProvider.extractUserId(claims)).thenReturn(userId);
        when(tokenProvider.extractRoles(claims)).thenReturn(List.of("DISPATCHER"));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer valid.jwt");
        accessor.setLeaveMutable(true);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(msg, channel);

        StompHeaderAccessor out = StompHeaderAccessor.wrap(result);
        assertThat(out.getUser()).isNotNull();
        assertThat(out.getUser().getName()).isEqualTo(userId.toString());
    }

    @Test
    @DisplayName("CONNECT without Authorization header throws MessageDeliveryException")
    void connect_missingAuth_throws() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    @DisplayName("CONNECT with invalid JWT throws MessageDeliveryException")
    void connect_invalidJwt_throws() {
        when(tokenProvider.parseAndValidate("bad")).thenThrow(new JwtException("expired"));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer bad");
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    @DisplayName("SUBSCRIBE with DRIVER role is rejected")
    void subscribe_driverRole_rejected() {
        var auth = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID(), null, List.of(new SimpleGrantedAuthority("ROLE_DRIVER")));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/vehicles");
        accessor.setUser(auth);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(MessageDeliveryException.class);
    }
}
