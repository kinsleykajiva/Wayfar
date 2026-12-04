package africa.jopen.wayfar.profile;

public enum AuthMethod {
    PASSWORD("Password"),
    PUBLIC_KEY("Public key"),
    KEYBOARD_INTERACTIVE("Keyboard interactive"),
    AGENT("SSH agent");

    private final String label;

    AuthMethod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
