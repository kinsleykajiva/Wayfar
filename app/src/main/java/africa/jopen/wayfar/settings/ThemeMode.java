package africa.jopen.wayfar.settings;

public enum ThemeMode {
    SYSTEM("Follow system"),
    LIGHT("Primer Light"),
    DARK("Primer Dark"),
    NORD_LIGHT("Nord Light"),
    NORD_DARK("Nord Dark"),
    CUPERTINO_LIGHT("Cupertino Light"),
    CUPERTINO_DARK("Cupertino Dark"),
    DRACULA("Dracula");

    private final String label;

    ThemeMode(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
