package org.mapiagame.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.mapiagame.domain.GameState;
import org.mapiagame.domain.Player;
import org.mapiagame.dto.GameStateSummary;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
public class RoomService {
    
    private final FileStore fileStore;
    private final ConcurrentHashMap<String, GameState> activeRooms = new ConcurrentHashMap<>();
    
    public RoomService(FileStore fileStore) {
        this.fileStore = fileStore;
    }
    
    public String createRoom(String name, int maxPlayers) {
        String roomId = "r-" + UUID.randomUUID().toString().substring(0, 8);
        GameState gameState = new GameState(roomId, name, maxPlayers);
        
        activeRooms.put(roomId, gameState);
        fileStore.saveRoomState(gameState);
        
        log.info("Created room: {} with name: {}", roomId, name);
        return roomId;
    }
    
    public List<GameStateSummary> listRooms() {
        return activeRooms.values().stream()
                .map(this::createRoomSummary)
                .collect(Collectors.toList());
    }
    
    public GameState getRoom(String roomId) {
        GameState room = activeRooms.get(roomId);
        if (room == null) {
            room = fileStore.loadRoomState(roomId);
            if (room != null) {
                activeRooms.put(roomId, room);
            }
        }
        return room;
    }
    
    public String joinRoom(String roomId, String nickname) {
        GameState room = getRoom(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        
        if (room.getPlayers().size() >= room.getMaxPlayers()) {
            throw new IllegalStateException("Room is full");
        }
        
        if (room.isGameStarted()) {
            throw new IllegalStateException("Game already started");
        }
        
        // Check if nickname is already taken
        boolean nicknameTaken = room.getPlayers().stream()
                .anyMatch(p -> p.getNickname().equalsIgnoreCase(nickname));
        if (nicknameTaken) {
            throw new IllegalArgumentException("Nickname already taken");
        }
        
        String playerId = "p-" + UUID.randomUUID().toString().substring(0, 8);
        String accessToken = UUID.randomUUID().toString();
        
        Player player = new Player(playerId, nickname, accessToken);
        room.addPlayer(player);
        
        fileStore.saveRoomState(room);
        fileStore.writeLog(roomId, nickname + " joined the room");
        
        log.info("Player {} joined room {}", nickname, roomId);
        return playerId;
    }
    
    public void leaveRoom(String roomId, String playerId) {
        GameState room = getRoom(roomId);
        if (room == null) {
            return;
        }
        
        Player player = room.getPlayer(playerId).orElse(null);
        if (player == null) {
            return;
        }
        
        String nickname = player.getNickname();
        room.removePlayer(playerId);
        
        // If room becomes empty, remove it
        if (room.getPlayers().isEmpty()) {
            activeRooms.remove(roomId);
            fileStore.deleteRoomState(roomId);
            log.info("Removed empty room: {}", roomId);
        } else {
            fileStore.saveRoomState(room);
        }
        
        fileStore.writeLog(roomId, nickname + " left the room");
        log.info("Player {} left room {}", nickname, roomId);
    }
    
    public GameStateSummary getRoomState(String roomId, String playerId) {
        GameState room = getRoom(roomId);
        if (room == null) {
            return null;
        }
        
        Player player = room.getPlayer(playerId).orElse(null);
        
        GameStateSummary summary = new GameStateSummary();
        summary.setRoomId(room.getRoomId());
        summary.setRoomName(room.getName());
        summary.setPhase(room.getPhase());
        summary.setAlivePlayers(room.getPlayers().stream()
                .map(GameStateSummary.PlayerSummary::from)
                .collect(Collectors.toList()));
        summary.setGameStarted(room.isGameStarted());
        summary.setWinner(room.getWinner());
        summary.setTotalPlayers(room.getPlayers().size());
        summary.setMaxPlayers(room.getMaxPlayers());
        summary.setRemainingSeconds(room.getRemainingSeconds());
        
        if (player != null) {
            summary.setMyRole(player.getRole());
        }
        
        return summary;
    }
    
    public boolean validateToken(String roomId, String playerId, String accessToken) {
        GameState room = getRoom(roomId);
        if (room == null) {
            return false;
        }
        
        return room.getPlayer(playerId)
                .map(p -> accessToken.equals(p.getAccessToken()))
                .orElse(false);
    }
    
    public void toggleReady(String roomId, String playerId) {
        GameState room = getRoom(roomId);
        if (room == null || room.isGameStarted()) {
            return;
        }
        
        Player player = room.getPlayer(playerId).orElse(null);
        if (player != null) {
            player.setReady(!player.isReady());
            fileStore.saveRoomState(room);
            log.info("Player {} toggled ready status to {} in room {}", 
                    player.getNickname(), player.isReady(), roomId);
        }
    }
    
    private GameStateSummary createRoomSummary(GameState gameState) {
        GameStateSummary summary = new GameStateSummary();
        summary.setRoomId(gameState.getRoomId());
        summary.setRoomName(gameState.getName());
        summary.setPhase(gameState.getPhase());
        summary.setGameStarted(gameState.isGameStarted());
        summary.setWinner(gameState.getWinner());
        summary.setTotalPlayers(gameState.getPlayers().size());
        summary.setMaxPlayers(gameState.getMaxPlayers());
        summary.setRemainingSeconds(gameState.getRemainingSeconds());
        return summary;
    }
}