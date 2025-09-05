package org.mapiagame.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.mapiagame.service.RoomService;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class WebSocketInterceptor implements ChannelInterceptor {
    
    private final RoomService roomService;
    
    public WebSocketInterceptor(RoomService roomService) {
        this.roomService = roomService;
    }
    
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            // Extract authentication info from headers
            List<String> roomIds = accessor.getNativeHeader("roomId");
            List<String> playerIds = accessor.getNativeHeader("playerId");
            List<String> accessTokens = accessor.getNativeHeader("accessToken");
            
            if (roomIds != null && !roomIds.isEmpty() && 
                playerIds != null && !playerIds.isEmpty() &&
                accessTokens != null && !accessTokens.isEmpty()) {
                
                String roomId = roomIds.get(0);
                String playerId = playerIds.get(0);
                String accessToken = accessTokens.get(0);
                
                // Validate token
                if (roomService.validateToken(roomId, playerId, accessToken)) {
                    // Set user principal
                    accessor.setUser(new WebSocketPrincipal(playerId, roomId));
                    log.debug("WebSocket connection authenticated for player {} in room {}", playerId, roomId);
                } else {
                    log.warn("Invalid WebSocket authentication for player {} in room {}", playerId, roomId);
                    return null; // Reject connection
                }
            }
        }
        
        return message;
    }
    
    public static class WebSocketPrincipal implements Principal {
        private final String playerId;
        private final String roomId;
        
        public WebSocketPrincipal(String playerId, String roomId) {
            this.playerId = playerId;
            this.roomId = roomId;
        }
        
        @Override
        public String getName() {
            return playerId;
        }
        
        public String getRoomId() {
            return roomId;
        }
        
        public String getPlayerId() {
            return playerId;
        }
    }
}