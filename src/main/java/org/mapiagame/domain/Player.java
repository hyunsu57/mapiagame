package org.mapiagame.domain;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Player {
    private String id;
    private String nickname;
    private Role role;
    private boolean alive = true;
    private boolean ready = false;
    private String accessToken;
    private boolean host = false;
    
    public Player(String id, String nickname, String accessToken) {
        this.id = id;
        this.nickname = nickname;
        this.accessToken = accessToken;
        this.alive = true;
        this.ready = false;
        this.host = false;
    }
    
    public boolean isAlive() {
        return alive;
    }
    
    public boolean isCivilianTeam() {
        return role == Role.DOCTOR || role == Role.DETECTIVE || role == Role.VILLAGER;
    }
    
    public boolean isMafia() {
        return role == Role.MAFIA;
    }
}