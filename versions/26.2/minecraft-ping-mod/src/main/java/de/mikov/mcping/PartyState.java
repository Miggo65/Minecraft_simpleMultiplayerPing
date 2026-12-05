package de.mikov.mcping;

public class PartyState {
    private String partyCode = "";
    private String serverId = "";
    private String instanceId = "";
    private String sessionId = "";

    public synchronized boolean inParty() {
        return !partyCode.isBlank() && !serverId.isBlank();
    }

    public synchronized void joinParty(String partyCode, String serverId) {
        this.partyCode = partyCode;
        this.serverId = serverId;
        // New party selection invalidates any previous session (relay v2)
        this.sessionId = "";
    }

    public synchronized void leaveParty() {
        this.partyCode = "";
        this.serverId = "";
        this.instanceId = "";
        this.sessionId = "";
    }

    public synchronized String partyCode() {
        return partyCode;
    }

    public synchronized String serverId() {
        return serverId;
    }

    public synchronized String instanceId() {
        return instanceId;
    }

    public synchronized void setInstanceId(String instanceId) {
        this.instanceId = instanceId == null ? "" : instanceId;
    }

    public synchronized String sessionId() {
        return sessionId;
    }

    public synchronized void setSessionId(String sessionId) {
        this.sessionId = sessionId == null ? "" : sessionId;
    }
}
