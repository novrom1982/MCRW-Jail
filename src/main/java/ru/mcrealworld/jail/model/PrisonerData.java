package ru.mcrealworld.jail.model;

import ru.mcrealworld.jail.api.JailType;

import java.util.UUID;

public class PrisonerData {
    private final UUID uuid;
    private String playerName;
    private JailType type;
    private int cellId; // -1 для СИЗО или общей зоны
    private long remainingSeconds; // -1 = бессрочно
    private String reason;
    private String jailer;
    private boolean noPay;
    private boolean wipeInventory;
    private boolean escaped;
    private int wavesCleared;
    private long nextWaveTimestamp; // epoch millis
    private String previousLocationSerialized;
    private String savedInventoryBase64;
    private String savedArmorBase64;
    private String savedOffhandBase64;
    private int savedExpLevel;
    private float savedExpProgress;
    private String prisonName = "default";

    public String getPrisonName() { return prisonName != null ? prisonName : "default"; }
    public void setPrisonName(String prisonName) { this.prisonName = (prisonName != null && !prisonName.isBlank()) ? prisonName.toLowerCase() : "default"; }

    public PrisonerData(UUID uuid, String playerName, JailType type, int cellId, long remainingSeconds,
                        String reason, String jailer, boolean noPay, boolean wipeInventory) {
        this.uuid = uuid;
        this.playerName = playerName;
        this.type = type;
        this.cellId = cellId;
        this.remainingSeconds = remainingSeconds;
        this.reason = reason;
        this.jailer = jailer;
        this.noPay = noPay;
        this.wipeInventory = wipeInventory;
        this.escaped = false;
        this.wavesCleared = 0;
        this.nextWaveTimestamp = 0L;
    }

    public UUID getUuid() { return uuid; }
    public String getPlayerName() { return playerName; }
    public void setPlayerName(String playerName) { this.playerName = playerName; }
    public JailType getType() { return type; }
    public void setType(JailType type) { this.type = type; }
    public int getCellId() { return cellId; }
    public void setCellId(int cellId) { this.cellId = cellId; }
    public long getRemainingSeconds() { return remainingSeconds; }
    public void setRemainingSeconds(long remainingSeconds) { this.remainingSeconds = remainingSeconds; }
    public boolean isInfinite() { return remainingSeconds < 0; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getJailer() { return jailer; }
    public void setJailer(String jailer) { this.jailer = jailer; }
    public boolean isNoPay() { return noPay; }
    public void setNoPay(boolean noPay) { this.noPay = noPay; }
    public boolean isWipeInventory() { return wipeInventory; }
    public void setWipeInventory(boolean wipeInventory) { this.wipeInventory = wipeInventory; }
    public boolean isEscaped() { return escaped; }
    public void setEscaped(boolean escaped) { this.escaped = escaped; }
    public int getWavesCleared() { return wavesCleared; }
    public void setWavesCleared(int wavesCleared) { this.wavesCleared = wavesCleared; }
    public long getNextWaveTimestamp() { return nextWaveTimestamp; }
    public void setNextWaveTimestamp(long nextWaveTimestamp) { this.nextWaveTimestamp = nextWaveTimestamp; }
    public String getPreviousLocationSerialized() { return previousLocationSerialized; }
    public void setPreviousLocationSerialized(String previousLocationSerialized) { this.previousLocationSerialized = previousLocationSerialized; }
    public String getSavedInventoryBase64() { return savedInventoryBase64; }
    public void setSavedInventoryBase64(String savedInventoryBase64) { this.savedInventoryBase64 = savedInventoryBase64; }
    public String getSavedArmorBase64() { return savedArmorBase64; }
    public void setSavedArmorBase64(String savedArmorBase64) { this.savedArmorBase64 = savedArmorBase64; }
    public String getSavedOffhandBase64() { return savedOffhandBase64; }
    public void setSavedOffhandBase64(String savedOffhandBase64) { this.savedOffhandBase64 = savedOffhandBase64; }
    public int getSavedExpLevel() { return savedExpLevel; }
    public void setSavedExpLevel(int savedExpLevel) { this.savedExpLevel = savedExpLevel; }
    public float getSavedExpProgress() { return savedExpProgress; }
    public void setSavedExpProgress(float savedExpProgress) { this.savedExpProgress = savedExpProgress; }
}
