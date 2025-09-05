package org.mapiagame.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import org.mapiagame.domain.Phase;
import org.mapiagame.domain.Role;
import org.mapiagame.domain.Player;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GameStateSummary {
    private String roomId;
    private String roomName;
    private Phase phase;
    private List<PlayerSummary> alivePlayers;
    private String lastDeath;
    private long remainingSeconds;
    private Role myRole;
    private boolean gameStarted;
    private String winner;
    private int totalPlayers;
    private int maxPlayers;
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlayerSummary {
        private String id;
        private String nickname;
        private boolean alive;
        private boolean host;
        private boolean ready;
        
        public static PlayerSummary from(Player player) {
            return new PlayerSummary(
                player.getId(),
                player.getNickname(),
                player.isAlive(),
                player.isHost(),
                player.isReady()
            );
        }
    }
}