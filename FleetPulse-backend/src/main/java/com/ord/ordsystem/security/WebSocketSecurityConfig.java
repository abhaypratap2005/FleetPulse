package com.ord.ordsystem.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.security.Principal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Authenticates STOMP WebSocket sessions using the JWT Bearer token sent in the
 * STOMP {@code CONNECT} native {@code Authorization} header and enforces role checks
 * on {@code SUBSCRIBE} frames.
 */
@Component
public class WebSocketSecurityConfig implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSecurityConfig.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> ALLOWED_ROLES = Set.of(
            "ROLE_DISPATCHER", "ROLE_FLEET_MANAGER", "ROLE_ADMIN"
    );

    private final JwtTokenProvider tokenProvider;

    public WebSocketSecurityConfig(JwtTokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (!StringUtils.hasText(authHeader) || !authHeader.startsWith(BEARER_PREFIX)) {
                throw new MessageDeliveryException("Missing or invalid Authorization header on WebSocket CONNECT");
            }

            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            try {
                Claims claims = tokenProvider.parseAndValidate(token);
                UUID userId = tokenProvider.extractUserId(claims);
                List<SimpleGrantedAuthority> authorities = tokenProvider.extractRoles(claims).stream()
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .toList();

                var auth = new UsernamePasswordAuthenticationToken(userId, null, authorities);
                accessor.setUser(auth);
                log.debug("Authenticated WebSocket STOMP session for user {}", userId);
            } catch (JwtException | IllegalArgumentException ex) {
                throw new MessageDeliveryException("Invalid JWT token on WebSocket CONNECT: " + ex.getMessage());
            }
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            Principal user = accessor.getUser();
            if (!(user instanceof Authentication auth) || !auth.isAuthenticated()) {
                throw new MessageDeliveryException("Unauthenticated WebSocket SUBSCRIBE rejected");
            }
            boolean authorized = auth.getAuthorities().stream()
                    .anyMatch(a -> ALLOWED_ROLES.contains(a.getAuthority()));
            if (!authorized) {
                throw new MessageDeliveryException("Insufficient role for WebSocket topic subscription");
            }
        }

        return message;
    }
}
