package com.ord.ordsystem.config;

import com.ord.ordsystem.security.WebSocketSecurityConfig;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Configures STOMP over WebSocket for real-time fleet location and dispatch updates.
 * <ul>
 *   <li>Endpoint {@code /ws/live} (SockJS fallback) and {@code /ws/live-raw} (native WS)</li>
 *   <li>Broker prefix {@code /topic} for server-to-client broadcasts</li>
 *   <li>App prefix {@code /app} for client-to-server STOMP messages</li>
 *   <li>Inbound channel interceptor authenticates STOMP CONNECT frames via JWT</li>
 * </ul>
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WebSocketSecurityConfig webSocketSecurityConfig;

    public WebSocketConfig(WebSocketSecurityConfig webSocketSecurityConfig) {
        this.webSocketSecurityConfig = webSocketSecurityConfig;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic");
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/live")
                .setAllowedOriginPatterns("*")
                .withSockJS();
        registry.addEndpoint("/ws/live-raw")
                .setAllowedOriginPatterns("*");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(webSocketSecurityConfig);
    }
}
