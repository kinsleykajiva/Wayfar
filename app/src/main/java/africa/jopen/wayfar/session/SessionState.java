package africa.jopen.wayfar.session;

public enum SessionState {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    AUTHENTICATING("Authenticating"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    OFFLINE("Offline"),
    ERROR("Error");

    private final String label;

    SessionState(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
