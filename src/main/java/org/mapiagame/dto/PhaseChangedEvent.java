package org.mapiagame.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import org.mapiagame.domain.Phase;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PhaseChangedEvent {
    private Phase phase;
    private long remainingSeconds;
    private String message;
    
    public PhaseChangedEvent(Phase phase, long remainingSeconds) {
        this.phase = phase;
        this.remainingSeconds = remainingSeconds;
    }
}