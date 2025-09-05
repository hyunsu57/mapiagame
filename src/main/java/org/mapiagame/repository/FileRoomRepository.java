package org.mapiagame.repository;

import org.mapiagame.domain.GameState;
import org.mapiagame.service.FileStore;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.Stream;

@Repository
public class FileRoomRepository {
    
    private final FileStore fileStore;
    private final String basePath;
    
    public FileRoomRepository(FileStore fileStore) {
        this.fileStore = fileStore;
        this.basePath = "./data"; // TODO: Get from configuration
    }
    
    public void save(GameState gameState) {
        fileStore.saveRoomState(gameState);
    }
    
    public GameState findById(String roomId) {
        return fileStore.loadRoomState(roomId);
    }
    
    public List<GameState> findAll() {
        List<GameState> rooms = new ArrayList<>();
        Path roomsPath = Paths.get(basePath, "rooms");
        
        if (!Files.exists(roomsPath)) {
            return rooms;
        }
        
        try (Stream<Path> files = Files.list(roomsPath)) {
            files.filter(path -> path.toString().endsWith(".json"))
                 .forEach(path -> {
                     String filename = path.getFileName().toString();
                     String roomId = filename.substring(0, filename.length() - 5); // Remove .json
                     GameState room = fileStore.loadRoomState(roomId);
                     if (room != null) {
                         rooms.add(room);
                     }
                 });
        } catch (IOException e) {
            throw new RuntimeException("Failed to list room files", e);
        }
        
        return rooms;
    }
    
    public void deleteById(String roomId) {
        fileStore.deleteRoomState(roomId);
    }
    
    public boolean existsById(String roomId) {
        Path roomPath = Paths.get(basePath, "rooms", roomId + ".json");
        return Files.exists(roomPath);
    }
}