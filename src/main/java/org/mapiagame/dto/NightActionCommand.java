package org.mapiagame.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NightActionCommand {
    public enum Type {
        MAFIA_KILL, DOCTOR_SAVE, DETECTIVE_CHECK
    }
    
    @NotBlank
    private String type;
    
    @NotBlank
    private String targetPlayerId;
    
    public Type getActionType() {
        return Type.valueOf(type);
    }
}