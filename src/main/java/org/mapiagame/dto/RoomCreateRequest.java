package org.mapiagame.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomCreateRequest {
    @NotBlank(message = "Room name is required")
    private String name;
    
    @Min(value = 5, message = "Minimum 5 players required")
    @Max(value = 15, message = "Maximum 15 players allowed")
    private int maxPlayers = 15;
}