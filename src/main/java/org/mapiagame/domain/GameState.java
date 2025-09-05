package org.mapiagame.domain;

import lombok.Data;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.Optional;

@Data
@NoArgsConstructor
public class GameState {
    private String roomId;
    private String name;
    private int maxPlayers = 15;
    private Phase phase = Phase.LOBBY;
    private List<Player> players = new ArrayList<>();
    private Map<String, String> votes = new HashMap<>(); // fromPlayerId -> toPlayerId
    private NightActions actions = new NightActions();
    private boolean gameStarted = false;
    private String winner; // "MAFIA" or "CIVILIAN" or null
    private long remainingSeconds = 0;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant createdAt = Instant.now();
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant updatedAt = Instant.now();
    
    public GameState(String roomId, String name, int maxPlayers) {
        this.roomId = roomId;
        this.name = name;
        this.maxPlayers = maxPlayers;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }
    
    public void addPlayer(Player player) {
        if (players.isEmpty()) {
            player.setHost(true);
        }
        players.add(player);
        updateTimestamp();
    }
    
    public void removePlayer(String playerId) {
        players.removeIf(p -> p.getId().equals(playerId));
        if (players.stream().noneMatch(Player::isHost) && !players.isEmpty()) {
            players.get(0).setHost(true);
        }
        updateTimestamp();
    }
    
    public Optional<Player> getPlayer(String playerId) {
        return players.stream().filter(p -> p.getId().equals(playerId)).findFirst();
    }
    
    public Optional<Player> getHost() {
        return players.stream().filter(Player::isHost).findFirst();
    }
    
    public List<Player> getAlivePlayers() {
        return players.stream().filter(Player::isAlive).toList();
    }
    
    public List<Player> getMafiaPlayers() {
        return players.stream().filter(p -> p.getRole() == Role.MAFIA && p.isAlive()).toList();
    }
    
    public List<Player> getCivilianPlayers() {
        return players.stream().filter(p -> p.isCivilianTeam() && p.isAlive()).toList();
    }
    
    public boolean isGameOver() {
        if (!gameStarted) return false;
        
        long mafiaCount = getMafiaPlayers().size();
        long civilianCount = getCivilianPlayers().size();
        
        if (mafiaCount == 0) {
            winner = "CIVILIAN";
            return true;
        }
        
        if (mafiaCount >= civilianCount) {
            winner = "MAFIA";
            return true;
        }
        
        return false;
    }
    
    public void clearVotes() {
        votes.clear();
        updateTimestamp();
    }
    
    public void updateTimestamp() {
        updatedAt = Instant.now();
    }
}