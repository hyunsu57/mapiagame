package org.mapiagame.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {
    public enum Type {
        PUBLIC, MAFIA, DEAD
    }
    
    private Type type;
    private String senderId;
    private String senderNickname;
    private String content;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant timestamp = Instant.now();
    
    public ChatMessage(Type type, String senderId, String senderNickname, String content) {
        this.type = type;
        this.senderId = senderId;
        this.senderNickname = senderNickname;
        this.content = content;
        this.timestamp = Instant.now();
    }
}