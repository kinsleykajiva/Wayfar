package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.profile.TerminalPrefs;
import africa.jopen.wayfar.session.SessionManager;
import com.techsenger.jeditermfx.core.TtyConnector;
import com.techsenger.jeditermfx.core.util.TermSize;
import com.techsenger.jeditermfx.ui.JediTermFxWidget;
import com.techsenger.jeditermfx.ui.settings.DefaultSettingsProvider;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ToolBar;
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

    public static void open(Stage owner, SessionManager manager, TerminalPrefs prefs, Runnable newTerminal) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("Terminal — " + manager.profile().target());
        stage.setMinWidth(640);
        stage.setMinHeight(400);

        JediTermFxWidget widget = new JediTermFxWidget(100, 30, new DefaultSettingsProvider());
        Button close = new Button("Close");
        ToolBar toolbar = new ToolBar(close);
        BorderPane root = new BorderPane(widget.getPane());
        root.setTop(toolbar);
        root.setPadding(new Insets(4));
        stage.setScene(new Scene(root, 900, 600));
        AtomicBoolean disposed = new AtomicBoolean();
        final ChannelShell[] channelRef = new ChannelShell[1];
        close.setOnAction(e -> stage.close());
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
        });
        stage.show();
        widget.getPreferredFocusableNode().requestFocus();

        Thread.ofVirtual().name("terminal-open").start(() -> {
            try {
                ChannelShell channel = manager.openShell(100, 30, prefs);
                channelRef[0] = channel;
                widget.setTtyConnector(new SshTtyConnector(channel));
                Platform.runLater(widget::start);
            } catch (Exception error) {
                Platform.runLater(() -> {
                    if (stage.isShowing()) Dialogs.error(stage, "Terminal could not open",
                            "The SSH terminal channel could not be opened. Check that the server permits interactive shells.", error);
                    stage.close();
                });
            }
        });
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
