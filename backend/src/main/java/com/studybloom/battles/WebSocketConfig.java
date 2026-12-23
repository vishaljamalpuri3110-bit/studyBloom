package com.studybloom.battles;

import com.studybloom.common.AppProperties;
import com.studybloom.identity.StudentPrincipal;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final String BATTLE_TOPIC_PREFIX = "/topic/battle/";

    private final AppProperties appProperties;
    private final BattleRoomRepository roomRepository;
    private final BattleParticipantRepository participantRepository;

    public WebSocketConfig(
            AppProperties appProperties,
            BattleRoomRepository roomRepository,
            BattleParticipantRepository participantRepository
    ) {
        this.appProperties = appProperties;
        this.roomRepository = roomRepository;
        this.participantRepository = participantRepository;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic");
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        String[] origins = appProperties.corsAllowedOrigins() != null
                ? appProperties.corsAllowedOrigins().toArray(String[]::new)
                : new String[]{"http://localhost:4200"};
        registry.addEndpoint("/ws")
                .setAllowedOrigins(origins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null && StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    String destination = accessor.getDestination();
                    if (destination != null && destination.startsWith(BATTLE_TOPIC_PREFIX)) {
                        if (!(accessor.getUser() instanceof Authentication auth)
                                || !(auth.getPrincipal() instanceof StudentPrincipal sp)) {
                            throw new AccessDeniedException("Authentication required to subscribe to battle rooms.");
                        }
                        String roomCode = destination.substring(BATTLE_TOPIC_PREFIX.length()).trim();
                        BattleRoom room = roomRepository.findByRoomCodeIgnoreCase(roomCode)
                                .orElseThrow(() -> new AccessDeniedException("Battle room not found."));
                        if (participantRepository.findByRoomIdAndUserId(room.getId(), sp.getUserId()).isEmpty()) {
                            throw new AccessDeniedException("Join this battle room before subscribing.");
                        }
                    }
                }
                return message;
            }
        });
    }
}
