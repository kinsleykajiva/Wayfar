package africa.jopen.wayfar.profile;

public enum TransferMode {
    BINARY("Binary"),
    TEXT("Text");

    private final String label;

    TransferMode(String label) {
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
