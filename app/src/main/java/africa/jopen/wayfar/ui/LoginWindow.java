package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.Fx;
import africa.jopen.wayfar.WayfarRuntime;
import africa.jopen.wayfar.profile.AuthMethod;
import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.profile.ProfileStore;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.session.ConnectionLog;
import africa.jopen.wayfar.session.KnownHostsStore;
import africa.jopen.wayfar.session.SessionManager;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.settings.WindowBoundsData;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Main login window matching the Bitvise Login screen layout.
 * Shows profile switcher, Login tab, Options, Terminal, SFTP tabs,
 * sidebar with large icon buttons, and connection log at the bottom.
 */
public class LoginWindow {
    private static final Logger LOG = LoggerFactory.getLogger(LoginWindow.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Stage stage;
    private final ProfileStore profileStore;
    private final KnownHostsStore knownHosts;
    private final SecretService secrets;
    private final AppSettings settings;
    private final WayfarRuntime runtime;

    // Current session state
    private Profile activeProfile;
    private SessionManager sessionManager;
    private ConnectionLog connectionLog;

    // UI Components
    private ComboBox<Profile> profilePicker;
    private Label profileHeader;
    private TabPane tabs;
    private Button sidebarSaveBtn, sidebarSaveAsBtn, sidebarTerminalBtn, sidebarSftpBtn;
    private Button loginBtn, exitBtn;
    private TextArea logArea;

    // Login tab fields
    private TextField hostField, portField, usernameField;
    private ComboBox<AuthMethod> authMethodCombo;
    private CheckBox storePasswordCheck, keyboardInteractiveFallbackCheck;
    private PasswordField passwordField;
    private ComboBox<String> elevationCombo;
    
    // Current logged-in state
    private boolean isLoggedIn = false;

    public LoginWindow(Stage stage, ProfileStore profileStore, KnownHostsStore knownHosts,
                       SecretService secrets, AppSettings settings, WayfarRuntime runtime) {
        this.stage = stage;
        this.profileStore = profileStore;
        this.knownHosts = knownHosts;
        this.secrets = secrets;
        this.settings = settings;
        this.runtime = runtime;

        // Load the first profile or create a default one
        List<Profile> profiles = profileStore.loadAll();
        if (profiles.isEmpty()) {
            Profile defaultProfile = Profile.createDefault("Default");
            profileStore.save(defaultProfile);
            profiles = List.of(defaultProfile);
        }
        this.activeProfile = profiles.get(0);
        this.connectionLog = new ConnectionLog();
    }

    public void show() {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("login-window");

        // Top: Profile header + links
        root.setTop(buildTopBar());

        // Center: Sidebar + TabPane
        HBox center = new HBox(10);
        center.getStyleClass().add("main-content");
        center.getChildren().addAll(buildSidebar(), buildTabPane());
        HBox.setHgrow(buildTabPane(), Priority.ALWAYS);
        root.setCenter(center);

        // Bottom: Connection log + buttons
        root.setBottom(buildBottomPane());

        Scene scene = new Scene(root, 980, 720);
        scene.getStylesheets().add(getClass().getResource("/africa/jopen/wayfar/ui/wayfar.css").toExternalForm());

        stage.setScene(scene);
        stage.setTitle("Wayfar - " + activeProfile.name);
        
        // Restore window bounds
        WindowBoundsData bounds = settings.mainWindowBounds;
        if (bounds != null && bounds.isValid()) {
            stage.setX(bounds.x);
            stage.setY(bounds.y);
            stage.setWidth(bounds.width);
            stage.setHeight(bounds.height);
        }

        stage.setOnCloseRequest(e -> {
            // Save window bounds
            settings.mainWindowBounds = new WindowBoundsData(
                stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()
            );
            settings.save();
            shutdown();
        });

        stage.show();

        // Load profile data into UI
        loadProfileToUI();
    }

    private HBox buildTopBar() {
        HBox top = new HBox(15);
        top.setPadding(new Insets(10, 15, 5, 15));
        top.setAlignment(Pos.CENTER_LEFT);

        // Profile picker
        profilePicker = new ComboBox<>();
        profilePicker.getItems().addAll(profileStore.loadAll());
        profilePicker.setValue(activeProfile);
        profilePicker.setPromptText("Select profile");
        profilePicker.getStyleClass().add("profile-picker");
        profilePicker.setOnAction(e -> switchProfile(profilePicker.getValue()));

        // Profile header label (bold name)
        profileHeader = new Label("Profile: " + activeProfile.name);
        profileHeader.getStyleClass().add("profile-header");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Top-right links
        Hyperlink popupSettingsLink = new Hyperlink("Popup settings");
        popupSettingsLink.setOnAction(e -> showProfileSettings());

        Hyperlink appSettingsLink = new Hyperlink("App settings");
        appSettingsLink.setOnAction(e -> showAppSettings());

        top.getChildren().addAll(
            profilePicker,
            profileHeader,
            spacer,
            popupSettingsLink,
            new Separator(Orientation.VERTICAL),
            appSettingsLink
        );

        return top;
    }

    private VBox buildSidebar() {
        VBox sidebar = new VBox(10);
        sidebar.setPadding(new Insets(10));
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(140);

        // Large icon buttons
        sidebarSaveBtn = createSidebarButton(Icons.SAVE, "Save profile", this::saveProfile);
        sidebarSaveAsBtn = createSidebarButton(Icons.SAVE_AS, "Save profile as", this::saveProfileAs);
        sidebarTerminalBtn = createSidebarButton(Icons.TERMINAL, "New terminal console", this::openTerminal);
        sidebarSftpBtn = createSidebarButton(Icons.FOLDER_OPEN, "New SFTP window", this::openSftp);

        // Terminal and SFTP buttons are disabled until logged in
        sidebarTerminalBtn.setDisable(true);
        sidebarSftpBtn.setDisable(true);

        sidebar.getChildren().addAll(
            sidebarSaveBtn,
            sidebarSaveAsBtn,
            new Separator(),
            sidebarTerminalBtn,
            sidebarSftpBtn
        );

        return sidebar;
    }

    private Button createSidebarButton(org.kordamp.ikonli.Ikon icon, String text, Runnable action) {
        Button btn = new Button(text);
        btn.setGraphic(Icons.icon(icon, 32));
        btn.setContentDisplay(ContentDisplay.TOP);
        btn.setAlignment(Pos.CENTER);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.getStyleClass().add("sidebar-button");
        btn.setOnAction(e -> action.run());
        return btn;
    }

    private TabPane buildTabPane() {
        tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("main-tabs");

        tabs.getTabs().addAll(
            buildLoginTab(),
            buildOptionsTab(),
            buildTerminalTab(),
            buildSftpTab(),
            buildNotesTab(),
            buildAboutTab()
        );

        return tabs;
    }

    private Tab buildLoginTab() {
        Tab tab = new Tab("Login");
        tab.setGraphic(Icons.icon(Icons.SERVER, 16));

        VBox content = new VBox(15);
        content.setPadding(new Insets(15));
        content.getStyleClass().add("login-tab");

        // Server group
        GridPane serverGroup = new GridPane();
        serverGroup.setHgap(10);
        serverGroup.setVgap(10);
        serverGroup.getStyleClass().add("form-group");

        Label serverLabel = new Label("Server");
        serverLabel.getStyleClass().add("group-title");
        serverGroup.add(serverLabel, 0, 0, 2, 1);

        serverGroup.add(new Label("Host:"), 0, 1);
        hostField = new TextField();
        hostField.setPromptText("example.com");
        serverGroup.add(hostField, 1, 1);

        serverGroup.add(new Label("Port:"), 0, 2);
        portField = new TextField("22");
        portField.setPrefColumnCount(6);
        serverGroup.add(portField, 1, 2);

        // Authentication group
        GridPane authGroup = new GridPane();
        authGroup.setHgap(10);
        authGroup.setVgap(10);
        authGroup.getStyleClass().add("form-group");

        Label authLabel = new Label("Authentication");
        authLabel.getStyleClass().add("group-title");
        authGroup.add(authLabel, 0, 0, 2, 1);

        authGroup.add(new Label("Username:"), 0, 1);
        usernameField = new TextField();
        usernameField.setPromptText("user");
        authGroup.add(usernameField, 1, 1);

        authGroup.add(new Label("Initial method:"), 0, 2);
        authMethodCombo = new ComboBox<>();
        authMethodCombo.getItems().addAll(AuthMethod.values());
        authMethodCombo.setValue(AuthMethod.PASSWORD);
        authMethodCombo.setOnAction(e -> onAuthMethodChanged());
        authGroup.add(authMethodCombo, 1, 2);

        storePasswordCheck = new CheckBox("Store encrypted password in profile");
        authGroup.add(storePasswordCheck, 1, 3);

        authGroup.add(new Label("Password:"), 0, 4);
        passwordField = new PasswordField();
        passwordField.setPromptText("••••••••");
        authGroup.add(passwordField, 1, 4);

        keyboardInteractiveFallbackCheck = new CheckBox("Enable password over keyboard-interactive fallback");
        authGroup.add(keyboardInteractiveFallbackCheck, 1, 5);

        authGroup.add(new Label("Elevation:"), 0, 6);
        elevationCombo = new ComboBox<>();
        elevationCombo.getItems().addAll("None", "sudo", "su");
        elevationCombo.setValue("None");
        authGroup.add(elevationCombo, 1, 6);

        // Links row
        HBox linksBox = new HBox(15);
        linksBox.setAlignment(Pos.CENTER_LEFT);
        
        Hyperlink proxyLink = new Hyperlink("Proxy settings");
        proxyLink.setGraphic(Icons.icon(Icons.NETWORK, 14));
        proxyLink.setOnAction(e -> showProxySettings());

        Hyperlink hostKeyLink = new Hyperlink("Host key manager");
        hostKeyLink.setGraphic(Icons.icon(Icons.SHIELD, 14));
        hostKeyLink.setOnAction(e -> showHostKeyManager());

        Hyperlink clientKeyLink = new Hyperlink("Client key manager");
        clientKeyLink.setGraphic(Icons.icon(Icons.KEY, 14));
        clientKeyLink.setOnAction(e -> showClientKeyManager());

        Hyperlink helpLink = new Hyperlink("Help");
        helpLink.setGraphic(Icons.icon(Icons.HELP, 14));

        linksBox.getChildren().addAll(proxyLink, hostKeyLink, clientKeyLink, helpLink);

        content.getChildren().addAll(serverGroup, authGroup, linksBox);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private Tab buildOptionsTab() {
        Tab tab = new Tab("Options");
        tab.setGraphic(Icons.icon(Icons.SETTINGS, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        CheckBox autoTerminal = new CheckBox("Auto-open terminal after login");
        CheckBox autoSftp = new CheckBox("Auto-open SFTP after login");
        CheckBox autoReconnect = new CheckBox("Auto-reconnect on connection loss");
        CheckBox startMinimized = new CheckBox("Start minimized to tray");

        HBox keepaliveBox = new HBox(10);
        keepaliveBox.setAlignment(Pos.CENTER_LEFT);
        Label keepaliveLabel = new Label("Keepalive interval (seconds):");
        Spinner<Integer> keepaliveSpinner = new Spinner<>(0, 300, 30, 10);
        keepaliveSpinner.setEditable(true);
        keepaliveSpinner.setPrefWidth(100);
        keepaliveBox.getChildren().addAll(keepaliveLabel, keepaliveSpinner);

        content.getChildren().addAll(
            autoTerminal,
            autoSftp,
            autoReconnect,
            keepaliveBox,
            startMinimized
        );

        // Bind to active profile
        autoTerminal.selectedProperty().addListener((o, old, val) -> activeProfile.autoOpenTerminal = val);
        autoSftp.selectedProperty().addListener((o, old, val) -> activeProfile.autoOpenSftp = val);
        autoReconnect.selectedProperty().addListener((o, old, val) -> activeProfile.autoReconnect = val);
        startMinimized.selectedProperty().addListener((o, old, val) -> activeProfile.startMinimized = val);
        keepaliveSpinner.valueProperty().addListener((o, old, val) -> activeProfile.keepaliveSeconds = val);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private Tab buildTerminalTab() {
        Tab tab = new Tab("Terminal");
        tab.setGraphic(Icons.icon(Icons.TERMINAL, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        content.getChildren().add(new Label("Terminal preferences (font, size, colors, scrollback, etc.)"));
        content.getChildren().add(new Label("TODO: Implement terminal preferences UI"));

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private Tab buildSftpTab() {
        Tab tab = new Tab("SFTP");
        tab.setGraphic(Icons.icon(Icons.FOLDER, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        content.getChildren().add(new Label("SFTP preferences (default folders, transfer settings, etc.)"));
        content.getChildren().add(new Label("TODO: Implement SFTP preferences UI"));

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private Tab buildNotesTab() {
        Tab tab = new Tab("Notes");
        tab.setGraphic(Icons.icon(Icons.EDIT, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        TextArea notesArea = new TextArea();
        notesArea.setPromptText("Free-form notes for this profile...");
        notesArea.setWrapText(true);
        VBox.setVgrow(notesArea, Priority.ALWAYS);
        
        notesArea.textProperty().addListener((o, old, val) -> activeProfile.notes = val);

        content.getChildren().add(notesArea);
        tab.setContent(content);

        return tab;
    }

    private Tab buildAboutTab() {
        Tab tab = new Tab("About");
        tab.setGraphic(Icons.icon(Icons.INFO, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));
        content.setAlignment(Pos.TOP_CENTER);

        Label appName = new Label("Wayfar");
        appName.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");

        Label version = new Label("Version 1.0.0-SNAPSHOT");
        Label description = new Label("Modern SSH and SFTP client");
        Label copyright = new Label("© 2026");

        content.getChildren().addAll(appName, version, description, copyright);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private VBox buildBottomPane() {
        VBox bottom = new VBox(10);
        bottom.setPadding(new Insets(10, 15, 15, 15));
        bottom.getStyleClass().add("bottom-pane");

        // Connection log
        Label logLabel = new Label("Connection log:");
        logLabel.getStyleClass().add("log-label");

        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.setWrapText(true);
        logArea.setPrefRowCount(6);
        logArea.getStyleClass().add("connection-log");

        // Buttons
        HBox buttonBox = new HBox(10);
        buttonBox.setAlignment(Pos.CENTER_RIGHT);

        loginBtn = new Button("Login");
        loginBtn.setGraphic(Icons.icon(Icons.CONNECT, 16));
        loginBtn.getStyleClass().add("accent");
        loginBtn.setOnAction(e -> toggleLogin());

        exitBtn = new Button("Exit");
        exitBtn.setGraphic(Icons.icon(Icons.CLOSE, 16));
        exitBtn.setOnAction(e -> {
            settings.save();
            Platform.exit();
        });

        buttonBox.getChildren().addAll(loginBtn, exitBtn);

        bottom.getChildren().addAll(logLabel, logArea, buttonBox);
        VBox.setVgrow(logArea, Priority.ALWAYS);

        return bottom;
    }

    private void loadProfileToUI() {
        if (activeProfile == null) return;

        // Update header
        profileHeader.setText("Profile: " + activeProfile.name);
        stage.setTitle(activeProfile.windowTitle("SSH Client"));

        // Load server fields
        hostField.setText(activeProfile.host);
        portField.setText(String.valueOf(activeProfile.port));
        usernameField.setText(activeProfile.username);
        authMethodCombo.setValue(activeProfile.authMethod);
        storePasswordCheck.setSelected(activeProfile.storePassword);
        keyboardInteractiveFallbackCheck.setSelected(activeProfile.keyboardInteractiveFallback);
        elevationCombo.setValue(activeProfile.elevation == null ? "None" : activeProfile.elevation);

        // Load password if stored
        if (activeProfile.storePassword && secrets != null) {
            String storedPassword = secrets.getSecret(secrets.passwordKey(activeProfile));
            if (storedPassword != null) {
                passwordField.setText(storedPassword);
            }
        }

        // Clear connection log
        logArea.clear();
    }

    private void saveProfileToModel() {
        activeProfile.host = hostField.getText().trim();
        try {
            activeProfile.port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            activeProfile.port = 22;
        }
        activeProfile.username = usernameField.getText().trim();
        activeProfile.authMethod = authMethodCombo.getValue();
        activeProfile.storePassword = storePasswordCheck.isSelected();
        activeProfile.keyboardInteractiveFallback = keyboardInteractiveFallbackCheck.isSelected();
        activeProfile.elevation = elevationCombo.getValue();

        // Store password if requested
        if (activeProfile.storePassword && !passwordField.getText().isEmpty()) {
            secrets.setSecret(secrets.passwordKey(activeProfile), passwordField.getText());
        }
        
        activeProfile.password = passwordField.getText();
    }

    private void toggleLogin() {
        if (isLoggedIn) {
            logout();
        } else {
            login();
        }
    }

    private void login() {
        // Save UI values to profile
        saveProfileToModel();

        // Validate
        if (!activeProfile.isRunnable()) {
            Dialogs.error("Missing Information", "Please fill in host, port, and username before connecting.", "");
            return;
        }

        // Create session manager
        sessionManager = new SessionManager(
            activeProfile,
            settings,
            connectionLog,
            knownHosts,
            secrets,
            context -> {
                // Host key prompter — context has host, port, keyType, fingerprint, stored, changed
                return FxPrompts.confirmHostKey(context.host(), context.fingerprint());
            },
            (title, message, secret) -> {
                // Interactive prompt
                return FxPrompts.prompt(title, message, secret);
            }
        );

        // Bind log to UI
        connectionLog.entries().addListener((javafx.collections.ListChangeListener<? super africa.jopen.wayfar.session.LogEntry>) change -> {
            Fx.run(() -> updateLogDisplay());
        });

        // Connect in background
        loginBtn.setDisable(true);
        loginBtn.setText("Connecting...");

        sessionManager.connect().whenComplete((result, error) -> {
            Fx.run(() -> {
                if (error != null) {
                    loginBtn.setDisable(false);
                    loginBtn.setText("Login");
                    String message = SessionManager.friendly(error);
                    Dialogs.error("Connection Failed", message, error.toString());
                } else {
                    onLoginSuccess();
                }
            });
        });
    }

    private void onLoginSuccess() {
        isLoggedIn = true;
        loginBtn.setText("Log out");
        loginBtn.setGraphic(Icons.icon(Icons.LOGOUT, 16));
        loginBtn.setDisable(false);

        // Enable terminal and SFTP buttons
        sidebarTerminalBtn.setDisable(false);
        sidebarSftpBtn.setDisable(false);

        // Auto-open windows
        if (activeProfile.autoOpenTerminal) {
            openTerminal();
        }
        if (activeProfile.autoOpenSftp) {
            openSftp();
        }

        // Update last connected time
        activeProfile.lastConnectedAt = java.time.Instant.now();
        profileStore.save(activeProfile);
    }

    private void logout() {
        if (sessionManager != null) {
            sessionManager.disconnect();
            sessionManager = null;
        }

        isLoggedIn = false;
        loginBtn.setText("Login");
        loginBtn.setGraphic(Icons.icon(Icons.CONNECT, 16));

        // Disable terminal and SFTP buttons
        sidebarTerminalBtn.setDisable(true);
        sidebarSftpBtn.setDisable(true);
    }

    private void updateLogDisplay() {
        StringBuilder sb = new StringBuilder();
        for (var entry : connectionLog.entries()) {
            String timestamp = entry.timestamp().format(TIME_FMT);
            sb.append("[").append(timestamp).append("] ");
            sb.append(entry.message()).append("\n");
        }
        logArea.setText(sb.toString());
        logArea.setScrollTop(Double.MAX_VALUE);
    }

    private void onAuthMethodChanged() {
        // Show/hide relevant fields based on auth method
        // For now, just keep it simple
    }

    private void switchProfile(Profile newProfile) {
        if (newProfile == null || newProfile.equals(activeProfile)) return;

        // If logged in, disconnect first
        if (isLoggedIn) {
            if (!Dialogs.confirm("Switch Profile", 
                    "You are currently connected. Disconnect and switch to " + newProfile.name + "?")) {
                profilePicker.setValue(activeProfile);
                return;
            }
            logout();
        }

        activeProfile = newProfile;
        connectionLog = new ConnectionLog();
        loadProfileToUI();
    }

    private void saveProfile() {
        saveProfileToModel();
        profileStore.save(activeProfile);
        Toasts.show("Profile saved: " + activeProfile.name);
    }

    private void saveProfileAs() {
        String newName = FxPrompts.textInput("Save Profile As", "Enter new profile name:", activeProfile.name + " (copy)");
        if (newName != null && !newName.isBlank()) {
            Profile copy = activeProfile.copy();
            copy.name = newName;
            profileStore.save(copy);
            profilePicker.getItems().add(copy);
            Toasts.show("Profile saved: " + newName);
        }
    }

    private void openTerminal() {
        if (!isLoggedIn || sessionManager == null) {
            Dialogs.warnText("Not Connected", "Please connect to a server first.", "");
            return;
        }

        // TODO: Open terminal window
        Toasts.show("Terminal window - TODO");
    }

    private void openSftp() {
        if (!isLoggedIn || sessionManager == null) {
            Dialogs.warnText("Not Connected", "Please connect to a server first.", "");
            return;
        }

        // TODO: Open SFTP window
        Toasts.show("SFTP window - TODO");
    }

    private void showProfileSettings() {
        // TODO: Show profile settings dialog
        Toasts.show("Profile settings - TODO");
    }

    private void showAppSettings() {
        SettingsDialog.show(stage, settings, new AppSettings.Store(), AppPaths.defaultPaths(), secrets, profileStore);
    }

    private void showProxySettings() {
        ProxyDialog.show(stage, activeProfile, secrets);
    }

    private void showHostKeyManager() {
        HostKeyManagerDialog.show(stage, knownHosts);
    }

    private void showClientKeyManager() {
        ClientKeyManagerDialog.show(stage, AppPaths.defaultPaths(), activeProfile, sessionManager, path -> {
            activeProfile.privateKeyPath = path.toString();
        });
    }

    public void shutdown() {
        if (sessionManager != null) {
            sessionManager.shutdown();
        }
    }

    public Stage stage() {
        return stage;
    }

    public SessionManager sessionManager() {
        return sessionManager;
    }
}
