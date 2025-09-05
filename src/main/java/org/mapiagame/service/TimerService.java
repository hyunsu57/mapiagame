package org.mapiagame.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.mapiagame.dto.PhaseChangedEvent;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class TimerService {
    
    private final SimpMessagingTemplate messagingTemplate;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(10);
    private final ConcurrentHashMap<String, ScheduledFuture<?>> roomTimers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> roomRemainingSeconds = new ConcurrentHashMap<>();
    
    public TimerService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }
    
    public void startTimer(String roomId, long seconds, Runnable onTimeout) {
        cancelTimer(roomId);
        
        roomRemainingSeconds.put(roomId, seconds);
        
        // Broadcast remaining time every second
        ScheduledFuture<?> countdownTask = scheduler.scheduleAtFixedRate(() -> {
            Long remaining = roomRemainingSeconds.get(roomId);
            if (remaining != null && remaining > 0) {
                remaining--;
                roomRemainingSeconds.put(roomId, remaining);
                
                // Broadcast timer update
                messagingTemplate.convertAndSend("/topic/room/" + roomId + "/timer", 
                    new PhaseChangedEvent(null, remaining, "Timer update"));
                
                log.debug("Timer update for room {}: {} seconds remaining", roomId, remaining);
            }
        }, 0, 1, TimeUnit.SECONDS);
        
        // Schedule timeout action
        ScheduledFuture<?> timeoutTask = scheduler.schedule(() -> {
            try {
                roomRemainingSeconds.remove(roomId);
                onTimeout.run();
                log.info("Timer expired for room: {}", roomId);
            } catch (Exception e) {
                log.error("Error executing timeout action for room: {}", roomId, e);
            }
        }, seconds, TimeUnit.SECONDS);
        
        // Store the timeout task (countdown will be cancelled when timeout executes)
        roomTimers.put(roomId, timeoutTask);
        
        log.info("Started timer for room: {} with {} seconds", roomId, seconds);
    }
    
    public void cancelTimer(String roomId) {
        ScheduledFuture<?> timer = roomTimers.remove(roomId);
        if (timer != null) {
            timer.cancel(false);
            log.debug("Cancelled timer for room: {}", roomId);
        }
        roomRemainingSeconds.remove(roomId);
    }
    
    public Long getRemainingSeconds(String roomId) {
        return roomRemainingSeconds.get(roomId);
    }
    
    public boolean hasActiveTimer(String roomId) {
        ScheduledFuture<?> timer = roomTimers.get(roomId);
        return timer != null && !timer.isDone();
    }
    
    public void shutdown() {
        roomTimers.values().forEach(timer -> timer.cancel(false));
        roomTimers.clear();
        roomRemainingSeconds.clear();
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}