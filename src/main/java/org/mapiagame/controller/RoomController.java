package org.mapiagame.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.mapiagame.dto.*;
import org.mapiagame.service.RoomService;
import org.mapiagame.service.GameService;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/rooms")
@Validated
public class RoomController {
    
    private final RoomService roomService;
    private final GameService gameService;
    
    public RoomController(RoomService roomService, GameService gameService) {
        this.roomService = roomService;
        this.gameService = gameService;
    }
    
    @PostMapping
    public ResponseEntity<?> createRoom(@Valid @RequestBody RoomCreateRequest request) {
        try {
            String roomId = roomService.createRoom(request.getName(), request.getMaxPlayers());
            return ResponseEntity.ok(Map.of("roomId", roomId));
        } catch (Exception e) {
            log.error("Failed to create room", e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
    
    @GetMapping
    public ResponseEntity<List<GameStateSummary>> listRooms() {
        List<GameStateSummary> rooms = roomService.listRooms();
        return ResponseEntity.ok(rooms);
    }
    
    @PostMapping("/{roomId}/join")
    public ResponseEntity<?> joinRoom(@PathVariable String roomId,
                                     @Valid @RequestBody JoinRoomRequest request) {
        try {
            String playerId = roomService.joinRoom(roomId, request.getNickname());
            GameStateSummary roomState = roomService.getRoomState(roomId, playerId);
            
            String accessToken = roomState != null ? 
                roomService.getRoom(roomId).getPlayer(playerId)
                    .map(p -> p.getAccessToken()).orElse(null) : null;
            
            return ResponseEntity.ok(Map.of(
                "playerId", playerId,
                "accessToken", accessToken != null ? accessToken : "",
                "roomState", roomState
            ));
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.warn("Failed to join room {}: {}", roomId, e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Error joining room {}", roomId, e);
            return ResponseEntity.internalServerError().body(Map.of("error", "Internal server error"));
        }
    }
    
    @PostMapping("/{roomId}/leave")
    public ResponseEntity<?> leaveRoom(@PathVariable String roomId,
                                      @RequestParam String playerId,
                                      @RequestParam String accessToken) {
        try {
            if (!roomService.validateToken(roomId, playerId, accessToken)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Invalid token"));
            }
            
            roomService.leaveRoom(roomId, playerId);
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.error("Error leaving room {}", roomId, e);
            return ResponseEntity.internalServerError().body(Map.of("error", "Internal server error"));
        }
    }
    
    @GetMapping("/{roomId}/state")
    public ResponseEntity<?> getRoomState(@PathVariable String roomId,
                                         @RequestParam(required = false) String playerId) {
        try {
            GameStateSummary roomState = roomService.getRoomState(roomId, playerId);
            if (roomState == null) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(roomState);
        } catch (Exception e) {
            log.error("Error getting room state for {}", roomId, e);
            return ResponseEntity.internalServerError().body(Map.of("error", "Internal server error"));
        }
    }
    
    @PostMapping("/{roomId}/start")
    public ResponseEntity<?> startGame(@PathVariable String roomId,
                                      @RequestParam String playerId,
                                      @RequestParam String accessToken) {
        try {
            if (!roomService.validateToken(roomId, playerId, accessToken)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Invalid token"));
            }
            
            // Check if player is host
            var room = roomService.getRoom(roomId);
            if (room == null) {
                return ResponseEntity.notFound().build();
            }
            
            var host = room.getHost();
            if (host.isEmpty() || !host.get().getId().equals(playerId)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Only host can start the game"));
            }
            
            gameService.startGame(roomId);
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.error("Error starting game in room {}", roomId, e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}