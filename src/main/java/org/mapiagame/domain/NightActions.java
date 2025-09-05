package org.mapiagame.domain;

import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.ArrayList;

@Data
@NoArgsConstructor
public class NightActions {
    private List<String> mafiaKills = new ArrayList<>();
    private List<String> doctorSaves = new ArrayList<>();
    private List<String> detectiveChecks = new ArrayList<>();
    
    public void addMafiaKill(String targetId) {
        mafiaKills.add(targetId);
    }
    
    public void addDoctorSave(String targetId) {
        doctorSaves.add(targetId);
    }
    
    public void addDetectiveCheck(String targetId) {
        detectiveChecks.add(targetId);
    }
    
    public void clear() {
        mafiaKills.clear();
        doctorSaves.clear();
        detectiveChecks.clear();
    }
}