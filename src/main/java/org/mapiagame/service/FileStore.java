package org.mapiagame.service;

import org.mapiagame.domain.GameState;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Slf4j
@Service
public class FileStore {
    
    private final ObjectMapper objectMapper;
    private final String basePath;
    private final boolean backupEveryPhase;
    private final ConcurrentHashMap<String, ReentrantReadWriteLock> roomLocks = new ConcurrentHashMap<>();
    
    public FileStore(@Value("${mafia.storage.basePath:./data}") String basePath,
                     @Value("${mafia.storage.backupEveryPhase:true}") boolean backupEveryPhase) {
        this.basePath = basePath;
        this.backupEveryPhase = backupEveryPhase;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        
        try {
            Files.createDirectories(Paths.get(basePath, "rooms"));
            Files.createDirectories(Paths.get(basePath, "logs"));
            Files.createDirectories(Paths.get(basePath, "backups"));
        } catch (IOException e) {
            log.error("Failed to create storage directories", e);
            throw new RuntimeException("Failed to initialize file store", e);
        }
    }
    
    public void saveRoomState(GameState gameState) {
        String roomId = gameState.getRoomId();
        ReentrantReadWriteLock lock = roomLocks.computeIfAbsent(roomId, k -> new ReentrantReadWriteLock());
        
        lock.writeLock().lock();
        try {
            Path roomPath = Paths.get(basePath, "rooms", roomId + ".json");
            Path tempPath = Paths.get(basePath, "rooms", roomId + ".tmp");
            
            // Write to temporary file first
            objectMapper.writeValue(tempPath.toFile(), gameState);
            
            // Atomic move
            Files.move(tempPath, roomPath, StandardCopyOption.REPLACE_EXISTING);
            
            // Create backup if needed
            if (backupEveryPhase) {
                createBackup(gameState);
            }
            
            log.debug("Saved room state for room: {}", roomId);
        } catch (IOException e) {
            log.error("Failed to save room state for room: {}", roomId, e);
            throw new RuntimeException("Failed to save room state", e);
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    public GameState loadRoomState(String roomId) {
        ReentrantReadWriteLock lock = roomLocks.computeIfAbsent(roomId, k -> new ReentrantReadWriteLock());
        
        lock.readLock().lock();
        try {
            Path roomPath = Paths.get(basePath, "rooms", roomId + ".json");
            if (!Files.exists(roomPath)) {
                return null;
            }
            
            GameState gameState = objectMapper.readValue(roomPath.toFile(), GameState.class);
            log.debug("Loaded room state for room: {}", roomId);
            return gameState;
        } catch (IOException e) {
            log.error("Failed to load room state for room: {}", roomId, e);
            return null;
        } finally {
            lock.readLock().unlock();
        }
    }
    
    public void deleteRoomState(String roomId) {
        ReentrantReadWriteLock lock = roomLocks.computeIfAbsent(roomId, k -> new ReentrantReadWriteLock());
        
        lock.writeLock().lock();
        try {
            Path roomPath = Paths.get(basePath, "rooms", roomId + ".json");
            Files.deleteIfExists(roomPath);
            log.debug("Deleted room state for room: {}", roomId);
        } catch (IOException e) {
            log.error("Failed to delete room state for room: {}", roomId, e);
        } finally {
            lock.writeLock().unlock();
            roomLocks.remove(roomId);
        }
    }
    
    private void createBackup(GameState gameState) {
        try {
            String roomId = gameState.getRoomId();
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            
            Path backupDir = Paths.get(basePath, "backups", roomId);
            Files.createDirectories(backupDir);
            
            Path backupPath = backupDir.resolve(timestamp + ".json");
            objectMapper.writeValue(backupPath.toFile(), gameState);
            
            log.debug("Created backup for room: {} at {}", roomId, backupPath);
        } catch (IOException e) {
            log.warn("Failed to create backup for room: {}", gameState.getRoomId(), e);
        }
    }
    
    public void writeLog(String roomId, String message) {
        try {
            String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
            Path logPath = Paths.get(basePath, "logs", roomId + "-" + date + ".log");
            
            String logEntry = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) 
                            + " - " + message + System.lineSeparator();
            
            Files.write(logPath, logEntry.getBytes(), 
                       Files.exists(logPath) ? 
                       java.nio.file.StandardOpenOption.APPEND : 
                       java.nio.file.StandardOpenOption.CREATE);
        } catch (IOException e) {
            log.warn("Failed to write log for room: {}", roomId, e);
        }
    }
}