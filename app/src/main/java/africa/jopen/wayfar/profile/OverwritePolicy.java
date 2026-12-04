package africa.jopen.wayfar.profile;

public enum OverwritePolicy {
    ASK("Ask"),
    OVERWRITE("Overwrite"),
    OVERWRITE_IF_NEWER("Overwrite if newer"),
    SKIP("Skip"),
    RENAME("Rename"),
    RESUME("Resume");

    private final String label;

    OverwritePolicy(String label) {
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
