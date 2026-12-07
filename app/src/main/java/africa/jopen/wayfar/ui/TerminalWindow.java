package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.TerminalPrefs;
import africa.jopen.wayfar.session.SessionManager;
import com.techsenger.jeditermfx.core.TtyConnector;
import com.techsenger.jeditermfx.core.util.TermSize;
import com.techsenger.jeditermfx.ui.JediTermFxWidget;
import com.techsenger.jeditermfx.ui.TerminalPanel;
import com.techsenger.jeditermfx.ui.settings.DefaultSettingsProvider;
import com.techsenger.jeditermfx.ui.settings.SettingsProvider;
import com.techsenger.jeditermfx.core.model.StyleState;
import com.techsenger.jeditermfx.core.model.TerminalTextBuffer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToolBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.apache.sshd.client.channel.ChannelShell;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/** Interactive JediTermFX terminal backed by a channel on the shared SSH session. */
public final class TerminalWindow {
    private TerminalWindow() {}

    public static Stage open(SessionManager manager, TerminalPrefs prefs, Runnable newTerminal) {
        return open(manager, prefs, newTerminal, null);
    }

    public static Stage open(SessionManager manager, TerminalPrefs prefs, Runnable newTerminal,
                             String initialRemotePath) {
        Stage stage = new Stage();
        // Independent top-level window: an owned stage would always stack above the
        // main window and make switching back to the main window impossible.
        ThemeManager.applyIcon(stage);
        stage.setTitle("Terminal — " + manager.profile().target()
                + (initialRemotePath == null || initialRemotePath.isBlank() ? "" : " — " + initialRemotePath));
        stage.setMinWidth(640);
        stage.setMinHeight(400);

        TerminalSettings terminalSettings = new TerminalSettings(prefs);
        FontTerminalWidget widget = new FontTerminalWidget(terminalSettings);
        Button close = new Button("Close");
        Button smaller = new Button("A−"), larger = new Button("A+");
        Button copy = new Button("Copy"), paste = new Button("Paste");
        Label fontLabel = new Label(prefs.fontFamily + " · " + prefs.fontSize + " pt");
        ToolBar toolbar = new ToolBar(copy, paste, new javafx.scene.control.Separator(), smaller, fontLabel, larger,
                new javafx.scene.control.Separator(), close);
        BorderPane root = new BorderPane(widget.getPane());
        root.setTop(toolbar);
        root.setPadding(new Insets(4));
        stage.setScene(new Scene(root, 900, 600));
        AtomicBoolean disposed = new AtomicBoolean();
        final ChannelShell[] channelRef = new ChannelShell[1];
        close.setOnAction(e -> stage.close());
        copy.setOnAction(e -> copySelection(widget));
        paste.setOnAction(e -> pasteClipboard(stage, widget, prefs));
        smaller.setOnAction(e -> {
            prefs.fontSize = Math.max(8, prefs.fontSize - 1);
            terminalSettings.fontSize = prefs.fontSize;
            fontLabel.setText(prefs.fontFamily + " · " + prefs.fontSize + " pt");
            widget.refreshFont();
        });
        larger.setOnAction(e -> {
            prefs.fontSize = Math.min(36, prefs.fontSize + 1);
            terminalSettings.fontSize = prefs.fontSize;
            fontLabel.setText(prefs.fontFamily + " · " + prefs.fontSize + " pt");
            widget.refreshFont();
        });
        stage.setOnCloseRequest(e -> {
            if (disposed.compareAndSet(false, true)) {
                widget.close();
                ChannelShell channel = channelRef[0];
                if (channel != null) channel.close(true);
            }
        });
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            boolean shortcut = e.isMetaDown() || e.isControlDown();
            if (shortcut && e.getCode() == KeyCode.T) { newTerminal.run(); e.consume(); }
            if (shortcut && e.getCode() == KeyCode.W) { stage.close(); e.consume(); }
            String selection = widget.getTerminalPanel().selectedTextProperty().get();
            if (shortcut && e.getCode() == KeyCode.C && selection != null && !selection.isEmpty()) {
                copySelection(widget); e.consume();
            }
            if (shortcut && e.getCode() == KeyCode.V) { pasteClipboard(stage, widget, prefs); e.consume(); }
        });
        stage.show();
        stage.toFront();
        widget.getPreferredFocusableNode().requestFocus();

        Thread.ofVirtual().name("terminal-open").start(() -> {
            try {
                ChannelShell channel = manager.openShell(100, 30, prefs);
                if(disposed.get()){channel.close(true);return;}
                channelRef[0] = channel;
                SshTtyConnector connector = new SshTtyConnector(channel);
                widget.setTtyConnector(connector);
                if (initialRemotePath != null && !initialRemotePath.isBlank())
                    connector.write("cd '" + initialRemotePath.replace("'", "'\\''") + "'\n");
                Platform.runLater(widget::start);
            } catch (Exception error) {
                Platform.runLater(() -> {
                    if (stage.isShowing()) Dialogs.error(stage, "Terminal could not open",
                            "The SSH terminal channel could not be opened. Check that the server permits interactive shells.", error);
                    stage.close();
                });
            }
        });
        return stage;
    }

    private static void copySelection(JediTermFxWidget widget) {
        String selected = widget.getTerminalPanel().selectedTextProperty().get();
        if (selected != null && !selected.isEmpty()) {
            ClipboardContent content = new ClipboardContent();
            content.putString(selected);
            Clipboard.getSystemClipboard().setContent(content);
        }
    }

    private static void pasteClipboard(Stage stage, JediTermFxWidget widget, TerminalPrefs prefs) {
        String text = Clipboard.getSystemClipboard().getString();
        if (text == null || text.isEmpty() || widget.getTtyConnector() == null) return;
        if (prefs.safePasteWarning && text.contains("\n")
                && !Dialogs.confirm(stage, "Paste multiple lines?", "The clipboard contains multiple lines. Pasting may run commands. Continue?")) return;
        try {
            widget.getTtyConnector().write(text);
        } catch (IOException error) {
            Dialogs.error(stage, "Paste failed", "The terminal could not send clipboard text.", error);
        }
    }

    /** JediTermFX reads these preferences through its settings provider. */
    private static final class TerminalSettings extends DefaultSettingsProvider {
        private final TerminalPrefs prefs;
        private volatile int fontSize;
        private TerminalSettings(TerminalPrefs prefs) {
            this.prefs = prefs;
            fontSize = Math.max(8, Math.min(36, prefs.fontSize));
        }
        @Override public javafx.scene.text.Font getTerminalFont() {
            return javafx.scene.text.Font.font(prefs.fontFamily, getTerminalFontSize());
        }
        @Override public float getTerminalFontSize() { return fontSize; }
        @Override public int getBufferMaxLinesCount() { return Math.max(100, prefs.scrollback); }
        @Override public boolean copyOnSelect() { return prefs.copyOnSelect; }
        @Override public boolean pasteOnMiddleMouseClick() { return prefs.pasteOnMiddleClick; }
        @Override public boolean audibleBell() { return prefs.bell; }
        @Override public int caretBlinkingMs() { return prefs.cursorBlink ? 505 : 0; }
    }

    private static final class FontTerminalWidget extends JediTermFxWidget {
        private FontTerminalWidget(SettingsProvider settings) { super(100, 30, settings); }
        @Override protected TerminalPanel createTerminalPanel(SettingsProvider settings, StyleState style,
                                                              TerminalTextBuffer buffer) {
            return new MutableTerminalPanel(settings, buffer, style);
        }
        private void refreshFont() { ((MutableTerminalPanel) getTerminalPanel()).refreshFont(); }
    }

    private static final class MutableTerminalPanel extends TerminalPanel {
        private MutableTerminalPanel(SettingsProvider settings, TerminalTextBuffer buffer, StyleState style) {
            super(settings, buffer, style);
        }
        private void refreshFont() { reinitFontAndResize(); }
    }

    private static final class SshTtyConnector implements TtyConnector {
        private final ChannelShell channel;
        private final InputStreamReader reader;
        private final OutputStream output;
        private volatile boolean closed;
        private SshTtyConnector(ChannelShell channel) {
            this.channel = channel;
            reader = new InputStreamReader(channel.getInvertedOut(), StandardCharsets.UTF_8);
            output = channel.getInvertedIn();
        }
        @Override public int read(char[] chars, int offset, int length) throws IOException { return reader.read(chars, offset, length); }
        @Override public void write(byte[] bytes) throws IOException { output.write(bytes); output.flush(); }
        @Override public void write(String text) throws IOException { output.write(text.getBytes(StandardCharsets.UTF_8)); output.flush(); }
        @Override public boolean isConnected() { return !closed && channel.isOpen(); }
        @Override public void resize(TermSize size) {
            try { channel.sendWindowChange(size.getColumns(), size.getRows()); } catch (IOException ignored) {}
        }
        @Override public int waitFor() throws InterruptedException {
            channel.waitFor(java.util.EnumSet.of(org.apache.sshd.client.channel.ClientChannelEvent.CLOSED), 0);
            return channel.getExitStatus() == null ? 0 : channel.getExitStatus();
        }
        @Override public boolean ready() throws IOException { return channel.isOpen(); }
        @Override public String getName() { return "SSH terminal"; }
        @Override public void close() { closed = true; try { reader.close(); } catch (IOException ignored) {} channel.close(true); }
    }
}
