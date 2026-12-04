package africa.jopen.wayfar.profile;

public class TerminalPrefs {
    public String fontFamily = defaultFont();
    public int fontSize = 14;
    public int scrollback = 5000;
    public boolean copyOnSelect = false;
    public boolean pasteOnMiddleClick = false;
    public boolean bell = true;
    public boolean cursorBlink = true;
    public String colorScheme = "XTerm";
    public boolean safePasteWarning = true;
    public boolean logSessionToFile = false;

    public TerminalPrefs copy() {
        TerminalPrefs p = new TerminalPrefs();
        p.fontFamily = fontFamily;
        p.fontSize = fontSize;
        p.scrollback = scrollback;
        p.copyOnSelect = copyOnSelect;
        p.pasteOnMiddleClick = pasteOnMiddleClick;
        p.bell = bell;
        p.cursorBlink = cursorBlink;
        p.colorScheme = colorScheme;
        p.safePasteWarning = safePasteWarning;
        p.logSessionToFile = logSessionToFile;
        return p;
    }

    private static String defaultFont() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("mac")) {
            return "Menlo";
        }
        if (os.contains("win")) {
            return "Consolas";
        }
        return "Monospaced";
    }
}
