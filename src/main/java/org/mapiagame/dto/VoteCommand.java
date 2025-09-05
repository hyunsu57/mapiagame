package org.mapiagame.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VoteCommand {
    @NotBlank
    private String fromPlayerId;
    
    @NotBlank
    private String toPlayerId;
}