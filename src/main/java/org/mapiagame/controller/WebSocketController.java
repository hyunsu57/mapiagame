package org.mapiagame.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;
import org.mapiagame.dto.*;
import org.mapiagame.service.GameService;
import org.mapiagame.service.RoomService;
import org.mapiagame.websocket.WebSocketInterceptor;

import java.security.Principal;

@Slf4j
@Controller
public class WebSocketController {
    
    private final GameService gameService;
    private final RoomService roomService;
    
    public WebSocketController(GameService gameService, RoomService roomService) {
        this.gameService = gameService;
        this.roomService = roomService;
    }
    
    @MessageMapping("/room/{roomId}/chat.public")
    public void handlePublicChat(@DestinationVariable String roomId, 
                                @Payload ChatMessage message,
                                Principal principal) {
        if (principal instanceof WebSocketInterceptor.WebSocketPrincipal) {
            WebSocketInterceptor.WebSocketPrincipal wsPrincipal = 
                (WebSocketInterceptor.WebSocketPrincipal) principal;
            
            message.setSenderId(wsPrincipal.getPlayerId());
            message.setType(ChatMessage.Type.PUBLIC);
            
            gameService.handleChat(roomId, message);
            log.debug("Public chat from {} in room {}: {}", 
                     wsPrincipal.getPlayerId(), roomId, message.getContent());
        }
    }
    
    @MessageMapping("/room/{roomId}/chat.mafia")
    public void handleMafiaChat(@DestinationVariable String roomId,
                               @Payload ChatMessage message,
                               Principal principal) {
        if (principal instanceof WebSocketInterceptor.WebSocketPrincipal) {
            WebSocketInterceptor.WebSocketPrincipal wsPrincipal = 
                (WebSocketInterceptor.WebSocketPrincipal) principal;
            
            message.setSenderId(wsPrincipal.getPlayerId());
            message.setType(ChatMessage.Type.MAFIA);
            
            gameService.handleChat(roomId, message);
            log.debug("Mafia chat from {} in room {}: {}", 
                     wsPrincipal.getPlayerId(), roomId, message.getContent());
        }
    }
    
    @MessageMapping("/room/{roomId}/chat.dead")
    public void handleDeadChat(@DestinationVariable String roomId,
                              @Payload ChatMessage message,
                              Principal principal) {
        if (principal instanceof WebSocketInterceptor.WebSocketPrincipal) {
            WebSocketInterceptor.WebSocketPrincipal wsPrincipal = 
                (WebSocketInterceptor.WebSocketPrincipal) principal;
            
            message.setSenderId(wsPrincipal.getPlayerId());
            message.setType(ChatMessage.Type.DEAD);
            
            gameService.handleChat(roomId, message);
            log.debug("Dead chat from {} in room {}: {}", 
                     wsPrincipal.getPlayerId(), roomId, message.getContent());
        }
    }
    
    @MessageMapping("/room/{roomId}/action.vote")
    public void handleVote(@DestinationVariable String roomId,
                          @Payload VoteCommand command,
                          Principal principal) {
        if (principal instanceof WebSocketInterceptor.WebSocketPrincipal) {
            WebSocketInterceptor.WebSocketPrincipal wsPrincipal = 
                (WebSocketInterceptor.WebSocketPrincipal) principal;
            
            command.setFromPlayerId(wsPrincipal.getPlayerId());
            
            gameService.handleVote(roomId, command);
            log.debug("Vote from {} to {} in room {}", 
                     wsPrincipal.getPlayerId(), command.getToPlayerId(), roomId);
        }
    }
    
    @MessageMapping("/room/{roomId}/action.night")
    public void handleNightAction(@DestinationVariable String roomId,
                                 @Payload NightActionCommand command,
                                 Principal principal) {
        if (principal instanceof WebSocketInterceptor.WebSocketPrincipal) {
            WebSocketInterceptor.WebSocketPrincipal wsPrincipal = 
                (WebSocketInterceptor.WebSocketPrincipal) principal;
            
            gameService.handleNightAction(roomId, command);
            log.debug("Night action {} from {} to {} in room {}", 
                     command.getType(), wsPrincipal.getPlayerId(), 
                     command.getTargetPlayerId(), roomId);
        }
    }
    
    @MessageMapping("/room/{roomId}/ready.toggle")
    public void toggleReady(@DestinationVariable String roomId,
                           Principal principal) {
        if (principal instanceof WebSocketInterceptor.WebSocketPrincipal) {
            WebSocketInterceptor.WebSocketPrincipal wsPrincipal = 
                (WebSocketInterceptor.WebSocketPrincipal) principal;
            
            roomService.toggleReady(roomId, wsPrincipal.getPlayerId());
            log.debug("Player {} toggled ready in room {}", 
                     wsPrincipal.getPlayerId(), roomId);
        }
    }
}