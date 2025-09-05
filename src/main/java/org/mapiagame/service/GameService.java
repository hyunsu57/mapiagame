package org.mapiagame.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.mapiagame.domain.*;
import org.mapiagame.dto.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@Slf4j
@Service
public class GameService {
    
    private final RoomService roomService;
    private final FileStore fileStore;
    private final TimerService timerService;
    private final SimpMessagingTemplate messagingTemplate;
    
    private final int nightSeconds;
    private final int daySeconds;
    private final int voteSeconds;
    private final String tiePolicy;
    
    // Room별 단일 스레드 실행기
    private final Map<String, ExecutorService> roomExecutors = new ConcurrentHashMap<>();
    
    public GameService(RoomService roomService, FileStore fileStore, TimerService timerService,
                       SimpMessagingTemplate messagingTemplate,
                       @Value("${mafia.timer.nightSeconds:60}") int nightSeconds,
                       @Value("${mafia.timer.daySeconds:120}") int daySeconds,
                       @Value("${mafia.timer.voteSeconds:45}") int voteSeconds,
                       @Value("${mafia.vote.tiePolicy:NO_LYNCH}") String tiePolicy) {
        this.roomService = roomService;
        this.fileStore = fileStore;
        this.timerService = timerService;
        this.messagingTemplate = messagingTemplate;
        this.nightSeconds = nightSeconds;
        this.daySeconds = daySeconds;
        this.voteSeconds = voteSeconds;
        this.tiePolicy = tiePolicy;
    }
    
    public void startGame(String roomId) {
        enqueueRoomEvent(roomId, () -> {
            GameState room = roomService.getRoom(roomId);
            if (room == null || room.isGameStarted()) {
                return;
            }
            
            List<Player> players = room.getPlayers();
            if (players.size() < 5) {
                broadcastError(roomId, "Need at least 5 players to start");
                return;
            }
            
            // Check if all players are ready
            boolean allReady = players.stream().allMatch(Player::isReady);
            if (!allReady) {
                broadcastError(roomId, "All players must be ready");
                return;
            }
            
            // Assign roles
            assignRoles(room);
            
            room.setGameStarted(true);
            room.setPhase(Phase.NIGHT);
            room.setRemainingSeconds(nightSeconds);
            
            fileStore.saveRoomState(room);
            fileStore.writeLog(roomId, "Game started with " + players.size() + " players");
            
            // Notify players of their roles
            notifyPlayerRoles(room);
            
            // Broadcast game start
            broadcastGameState(roomId);
            
            // Start night timer
            timerService.startTimer(roomId, nightSeconds, () -> enqueueRoomEvent(roomId, () -> processNightPhase(roomId)));
            
            log.info("Game started in room: {}", roomId);
        });
    }
    
    public void handleVote(String roomId, VoteCommand command) {
        enqueueRoomEvent(roomId, () -> {
            GameState room = roomService.getRoom(roomId);
            if (room == null || room.getPhase() != Phase.VOTE) {
                return;
            }
            
            Player voter = room.getPlayer(command.getFromPlayerId()).orElse(null);
            Player target = room.getPlayer(command.getToPlayerId()).orElse(null);
            
            if (voter == null || target == null || !voter.isAlive() || !target.isAlive()) {
                return;
            }
            
            room.getVotes().put(command.getFromPlayerId(), command.getToPlayerId());
            fileStore.saveRoomState(room);
            
            broadcastGameState(roomId);
            
            log.info("Player {} voted for {} in room {}", voter.getNickname(), target.getNickname(), roomId);
        });
    }
    
    public void handleNightAction(String roomId, NightActionCommand command) {
        enqueueRoomEvent(roomId, () -> {
            GameState room = roomService.getRoom(roomId);
            if (room == null || room.getPhase() != Phase.NIGHT) {
                return;
            }
            
            Player actor = room.getPlayer(command.getTargetPlayerId()).orElse(null); // This should be the actor, not target
            if (actor == null || !actor.isAlive()) {
                return;
            }
            
            NightActionCommand.Type actionType = command.getActionType();
            String targetId = command.getTargetPlayerId();
            
            switch (actionType) {
                case MAFIA_KILL:
                    if (actor.getRole() == Role.MAFIA) {
                        room.getActions().addMafiaKill(targetId);
                    }
                    break;
                case DOCTOR_SAVE:
                    if (actor.getRole() == Role.DOCTOR) {
                        room.getActions().addDoctorSave(targetId);
                    }
                    break;
                case DETECTIVE_CHECK:
                    if (actor.getRole() == Role.DETECTIVE) {
                        room.getActions().addDetectiveCheck(targetId);
                    }
                    break;
            }
            
            fileStore.saveRoomState(room);
            log.info("Night action {} performed in room {}", actionType, roomId);
        });
    }
    
    public void handleChat(String roomId, ChatMessage message) {
        enqueueRoomEvent(roomId, () -> {
            GameState room = roomService.getRoom(roomId);
            if (room == null) {
                return;
            }
            
            Player sender = room.getPlayer(message.getSenderId()).orElse(null);
            if (sender == null) {
                return;
            }
            
            // Validate chat permissions
            if (!validateChatPermission(room, sender, message.getType())) {
                return;
            }
            
            // Broadcast chat message
            if (message.getType() == ChatMessage.Type.MAFIA) {
                // Only to mafia players
                room.getPlayers().stream()
                    .filter(p -> p.getRole() == Role.MAFIA)
                    .forEach(p -> messagingTemplate.convertAndSendToUser(
                        p.getId(), "/queue/room/" + roomId + "/chat", message));
            } else if (message.getType() == ChatMessage.Type.DEAD) {
                // Only to dead players
                room.getPlayers().stream()
                    .filter(p -> !p.isAlive())
                    .forEach(p -> messagingTemplate.convertAndSendToUser(
                        p.getId(), "/queue/room/" + roomId + "/chat", message));
            } else {
                // Public chat to all players
                messagingTemplate.convertAndSend("/topic/room/" + roomId + "/chat", message);
            }
            
            log.debug("Chat message from {} in room {}: {}", sender.getNickname(), roomId, message.getContent());
        });
    }
    
    private void assignRoles(GameState room) {
        List<Player> players = room.getPlayers();
        int playerCount = players.size();
        int mafiaCount = calculateMafiaCount(playerCount);
        
        Collections.shuffle(players);
        
        // Assign mafia
        for (int i = 0; i < mafiaCount; i++) {
            players.get(i).setRole(Role.MAFIA);
        }
        
        // Assign special roles
        if (playerCount >= 6) {
            players.get(mafiaCount).setRole(Role.DOCTOR);
        }
        if (playerCount >= 7) {
            players.get(mafiaCount + 1).setRole(Role.DETECTIVE);
        }
        
        // Assign remaining as villagers
        for (int i = mafiaCount + (playerCount >= 6 ? 1 : 0) + (playerCount >= 7 ? 1 : 0); i < playerCount; i++) {
            players.get(i).setRole(Role.VILLAGER);
        }
        
        log.info("Assigned roles in room {}: {} mafia, {} special, {} villagers", 
                room.getRoomId(), mafiaCount, 
                (playerCount >= 6 ? 1 : 0) + (playerCount >= 7 ? 1 : 0),
                playerCount - mafiaCount - (playerCount >= 6 ? 1 : 0) - (playerCount >= 7 ? 1 : 0));
    }
    
    private int calculateMafiaCount(int playerCount) {
        if (playerCount <= 6) return 1;
        if (playerCount <= 9) return 2;
        if (playerCount <= 12) return 3;
        return 4;
    }
    
    private void processNightPhase(String roomId) {
        GameState room = roomService.getRoom(roomId);
        if (room == null) return;
        
        NightActions actions = room.getActions();
        
        // Process actions in order: Doctor -> Mafia -> Detective
        Set<String> saved = new HashSet<>(actions.getDoctorSaves());
        Set<String> killed = new HashSet<>(actions.getMafiaKills());
        killed.removeAll(saved); // Remove saved players from kills
        
        // Kill players
        for (String playerId : killed) {
            Player player = room.getPlayer(playerId).orElse(null);
            if (player != null) {
                player.setAlive(false);
                fileStore.writeLog(roomId, player.getNickname() + " was killed during the night");
            }
        }
        
        // Process detective checks
        for (String targetId : actions.getDetectiveChecks()) {
            Player detective = room.getPlayers().stream()
                    .filter(p -> p.getRole() == Role.DETECTIVE && p.isAlive())
                    .findFirst().orElse(null);
            Player target = room.getPlayer(targetId).orElse(null);
            
            if (detective != null && target != null) {
                String result = target.getRole() == Role.MAFIA ? "MAFIA" : "NOT_MAFIA";
                messagingTemplate.convertAndSendToUser(detective.getId(), 
                        "/queue/room/" + roomId + "/detective", 
                        Map.of("target", target.getNickname(), "result", result));
            }
        }
        
        // Clear actions
        actions.clear();
        
        // Check win condition
        if (room.isGameOver()) {
            endGame(room);
            return;
        }
        
        // Move to day phase
        room.setPhase(Phase.DAY);
        room.setRemainingSeconds(daySeconds);
        fileStore.saveRoomState(room);
        
        broadcastGameState(roomId);
        timerService.startTimer(roomId, daySeconds, () -> enqueueRoomEvent(roomId, () -> moveToDayPhase(roomId)));
    }
    
    private void moveToDayPhase(String roomId) {
        GameState room = roomService.getRoom(roomId);
        if (room == null) return;
        
        room.setPhase(Phase.VOTE);
        room.setRemainingSeconds(voteSeconds);
        room.clearVotes();
        fileStore.saveRoomState(room);
        
        broadcastGameState(roomId);
        timerService.startTimer(roomId, voteSeconds, () -> enqueueRoomEvent(roomId, () -> processVotePhase(roomId)));
    }
    
    private void processVotePhase(String roomId) {
        GameState room = roomService.getRoom(roomId);
        if (room == null) return;
        
        Map<String, String> votes = room.getVotes();
        
        // Count votes
        Map<String, Long> voteCounts = votes.values().stream()
                .collect(Collectors.groupingBy(v -> v, Collectors.counting()));
        
        Optional<String> executed = Optional.empty();
        
        if (!voteCounts.isEmpty()) {
            long maxVotes = voteCounts.values().stream().mapToLong(Long::longValue).max().orElse(0);
            List<String> topVoted = voteCounts.entrySet().stream()
                    .filter(e -> e.getValue() == maxVotes)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toList());
            
            if (topVoted.size() == 1) {
                executed = Optional.of(topVoted.get(0));
            } else if ("REVOTE".equals(tiePolicy)) {
                // TODO: Implement revote logic
                log.info("Tie in voting, should revote");
            }
        }
        
        // Execute player if any
        if (executed.isPresent()) {
            Player player = room.getPlayer(executed.get()).orElse(null);
            if (player != null) {
                player.setAlive(false);
                fileStore.writeLog(roomId, player.getNickname() + " was executed");
            }
        }
        
        // Check win condition
        if (room.isGameOver()) {
            endGame(room);
            return;
        }
        
        // Move to night phase
        room.setPhase(Phase.NIGHT);
        room.setRemainingSeconds(nightSeconds);
        fileStore.saveRoomState(room);
        
        broadcastGameState(roomId);
        timerService.startTimer(roomId, nightSeconds, () -> enqueueRoomEvent(roomId, () -> processNightPhase(roomId)));
    }
    
    private void endGame(GameState room) {
        room.setPhase(Phase.RESOLUTION);
        timerService.cancelTimer(room.getRoomId());
        fileStore.saveRoomState(room);
        fileStore.writeLog(room.getRoomId(), "Game ended. Winner: " + room.getWinner());
        
        broadcastGameState(room.getRoomId());
        log.info("Game ended in room {}, winner: {}", room.getRoomId(), room.getWinner());
    }
    
    private void notifyPlayerRoles(GameState room) {
        for (Player player : room.getPlayers()) {
            messagingTemplate.convertAndSendToUser(player.getId(), 
                    "/queue/room/" + room.getRoomId() + "/role",
                    Map.of("role", player.getRole().name()));
        }
    }
    
    private void broadcastGameState(String roomId) {
        GameStateSummary summary = roomService.getRoomState(roomId, null);
        messagingTemplate.convertAndSend("/topic/room/" + roomId + "/state", summary);
    }
    
    private void broadcastError(String roomId, String message) {
        messagingTemplate.convertAndSend("/topic/room/" + roomId + "/error", 
                Map.of("message", message));
    }
    
    private boolean validateChatPermission(GameState room, Player sender, ChatMessage.Type type) {
        switch (type) {
            case PUBLIC:
                return room.getPhase() == Phase.DAY && sender.isAlive();
            case MAFIA:
                return room.getPhase() == Phase.NIGHT && sender.getRole() == Role.MAFIA && sender.isAlive();
            case DEAD:
                return !sender.isAlive();
            default:
                return false;
        }
    }
    
    private void enqueueRoomEvent(String roomId, Runnable event) {
        ExecutorService executor = roomExecutors.computeIfAbsent(roomId, 
                k -> Executors.newSingleThreadExecutor());
        executor.submit(event);
    }
    
    public void shutdownRoomExecutor(String roomId) {
        ExecutorService executor = roomExecutors.remove(roomId);
        if (executor != null) {
            executor.shutdown();
        }
    }
}