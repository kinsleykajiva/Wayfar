package africa.jopen.wayfar.ui;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.Fx;
import africa.jopen.wayfar.WayfarRuntime;
import africa.jopen.wayfar.profile.AuthMethod;
import africa.jopen.wayfar.profile.ConnectionType;
import africa.jopen.wayfar.profile.Profile;
import africa.jopen.wayfar.profile.ProfileStore;
import africa.jopen.wayfar.profile.SecureProfileFile;
import africa.jopen.wayfar.profile.SecretService;
import africa.jopen.wayfar.session.ConnectionLog;
import africa.jopen.wayfar.session.FtpSessionManager;
import africa.jopen.wayfar.session.KnownHostsStore;
import africa.jopen.wayfar.session.SessionManager;
import africa.jopen.wayfar.settings.AppSettings;
import africa.jopen.wayfar.settings.WindowBoundsData;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.kordamp.ikonli.Ikon;

/**
 * Main profile and connection window. It keeps connection setup central and
 * exposes session actions only after a successful login.
 */
public class LoginWindow {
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
    private FtpSessionManager ftpSessionManager;
    private ConnectionLog connectionLog;
    private final List<Stage> sessionWindows = new CopyOnWriteArrayList<>();

    // UI Components
    private ComboBox<Profile> profilePicker;
    private Label profileHeader;
    private Label profileSubtitle;
    private Label loginSubtitle;
    private Label authHintLabel;
    private Label authGroupLabel;
    private Label connectionTypeNote;
    private Circle profileColorDot;
    private TabPane tabs;
    private ComboBox<ConnectionType> connectionTypeCombo;
    private VBox connectionToolsCard;
    private HBox authMethodRow, fallbackRow, elevationRow;
    private Button terminalBtn, sftpBtn;
    private Button loginBtn, exitBtn;
    private MenuButton windowsMenuButton;
    private Stage sftpWindow;
    private Stage ftpWindow;
    private TextArea logArea;
    private TitledPane logPane;
    private Label connectionStateLabel;
    private Circle connectionStateDot;

    // Login tab fields
    private TextField hostField, portField, usernameField;
    private ComboBox<AuthMethod> authMethodCombo;
    private CheckBox storePasswordCheck, keyboardInteractiveFallbackCheck;
    private PasswordField passwordField;
    private ComboBox<String> elevationCombo;
    private TextArea notesArea;
    
    // Current logged-in state
    private boolean isLoggedIn = false;
    private boolean shuttingDown;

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
        secrets.setMasterPasswordProvider(FxPrompts.masterPasswordProvider(() -> stage));
        BorderPane root = new BorderPane();
        root.getStyleClass().add("login-window");
        root.setTop(buildTopBar());
        root.setCenter(buildTabPane());
        root.setBottom(buildBottomPane());

        Scene scene = new Scene(root, 1100, 760);
        scene.getStylesheets().add(getClass().getResource("/africa/jopen/wayfar/ui/wayfar.css").toExternalForm());
        installWindowShortcuts(scene);

        stage.setScene(scene);
        ThemeManager.applyIcon(stage);
        stage.setTitle("Wayfar - " + activeProfile.name);
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        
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
            if(settings.closeToTray&&runtime.canMinimizeToTray()) {
                e.consume();
                stage.hide();
            } else {
                shutdown();
            }
        });

        stage.show();

        // Load profile data into UI
        loadProfileToUI();
    }

    private HBox buildTopBar() {
        HBox top = new HBox(12);
        top.setPadding(new Insets(12, 20, 12, 20));
        top.setAlignment(Pos.CENTER_LEFT);
        top.getStyleClass().add("wayfar-header");

        Label brand = new Label("WAYFAR");
        brand.getStyleClass().add("brand-mark");
        Label brandCaption = new Label("SSH / FTP CLIENT");
        brandCaption.getStyleClass().add("brand-caption");
        VBox brandBlock = new VBox(1, brand, brandCaption);

        Separator divider = new Separator(Orientation.VERTICAL);
        divider.setPrefHeight(32);

        profilePicker = new ComboBox<>();
        profilePicker.getItems().addAll(profileStore.loadAll());
        profilePicker.setValue(activeProfile);
        profilePicker.setPromptText("Select profile");
        profilePicker.getStyleClass().add("profile-picker");
        profilePicker.setCellFactory(list -> profileCell());
        profilePicker.setButtonCell(profileCell());
        profilePicker.setPrefWidth(220);
        profilePicker.setOnAction(e -> switchProfile(profilePicker.getValue()));

        profileHeader = new Label("Profile: " + activeProfile.name);
        profileHeader.getStyleClass().add("profile-header");
        profileSubtitle = new Label();
        profileSubtitle.getStyleClass().add("muted");
        profileColorDot = new Circle(6);
        updateProfileSummary();
        VBox profileSummary = new VBox(2, profileHeader, profileSubtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        MenuButton profileActions = new MenuButton("Profile");
        profileActions.setGraphic(Icons.icon(Icons.ACCOUNT, 15));
        profileActions.getStyleClass().add("header-action");
        MenuItem newProfile = new MenuItem("New profile", Icons.icon(Icons.PLUS, 15));
        newProfile.setOnAction(e -> newProfile());
        MenuItem duplicateProfile = new MenuItem("Duplicate current profile…", Icons.icon(Icons.SAVE_AS, 15));
        duplicateProfile.setOnAction(e -> saveProfileAs());
        MenuItem deleteProfile = new MenuItem("Delete current profile…", Icons.icon(Icons.DELETE, 15));
        deleteProfile.setOnAction(e -> deleteProfile());
        MenuItem importProfile = new MenuItem("Open .wayfar profile…", Icons.icon(Icons.FOLDER_OPEN, 15));
        importProfile.setOnAction(e -> importSecureProfile());
        profileActions.getItems().addAll(newProfile, duplicateProfile, importProfile,
                new SeparatorMenuItem(), deleteProfile);
        Button saveProfile = new Button("Save", Icons.icon(Icons.SAVE, 15));
        saveProfile.setTooltip(new Tooltip("Save current profile"));
        saveProfile.setAccessibleText("Save current profile");
        saveProfile.getStyleClass().add("header-action");
        saveProfile.setOnAction(e -> saveProfile());
        Button profileSettings = new Button("Profile settings");
        profileSettings.setGraphic(Icons.icon(Icons.EDIT, 15));
        profileSettings.getStyleClass().add("header-action");
        profileSettings.setOnAction(e -> showProfileSettings());
        Button appSettings = new Button("Settings");
        appSettings.setGraphic(Icons.icon(Icons.SETTINGS, 15));
        appSettings.getStyleClass().add("header-action");
        appSettings.setOnAction(e -> showAppSettings());

        windowsMenuButton = new MenuButton("Windows");
        windowsMenuButton.setGraphic(Icons.icon(Icons.WINDOWS, 15));
        windowsMenuButton.getStyleClass().add("header-action");
        windowsMenuButton.setTooltip(new Tooltip("Switch between the main window, terminals and file browsers"));
        windowsMenuButton.setOnShowing(e -> rebuildWindowsMenu());

        top.getChildren().addAll(brandBlock, divider, profileColorDot, profileSummary, profilePicker,
                spacer, windowsMenuButton, profileActions, saveProfile, profileSettings, appSettings);

        return top;
    }

    private ListCell<Profile> profileCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Profile profile, boolean empty) {
                super.updateItem(profile, empty);
                if (empty || profile == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label name = new Label(profile.name);
                    ConnectionType type = profile.connectionType == null ? ConnectionType.SSH : profile.connectionType;
                    Label protocol = new Label(type.label());
                    protocol.getStyleClass().add(type == ConnectionType.FTP ? "profile-protocol-ftp" : "profile-protocol-ssh");
                    Label target = new Label(profile.host == null || profile.host.isBlank()
                            ? "Not configured" : profile.target());
                    target.getStyleClass().add("muted");
                    VBox labels = new VBox(1, new HBox(6, name, protocol), target);
                    setText(null);
                    setGraphic(new HBox(8, colorDot(profile.colorTag, 9), labels));
                }
            }
        };
    }

    private Node colorDot(String value, double radius) {
        Circle dot = new Circle(radius);
        try {
            dot.setFill(Color.web(value == null || value.isBlank() ? "#4f8cff" : value));
        } catch (IllegalArgumentException ignored) {
            dot.setFill(Color.web("#4f8cff"));
        }
        return dot;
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

        VBox content = new VBox(18);
        content.setPadding(new Insets(22, 28, 18, 28));
        content.setAlignment(Pos.TOP_CENTER);
        content.getStyleClass().add("login-tab");

        Label heading = new Label("Connect to a server");
        heading.getStyleClass().add("screen-heading");
        loginSubtitle = new Label("Choose a saved profile or enter the SSH connection details.");
        loginSubtitle.getStyleClass().add("screen-subtitle");
        VBox intro = new VBox(3, heading, loginSubtitle);

        // Server group
        VBox serverGroup = new VBox(12);
        serverGroup.getStyleClass().add("section-card");
        Label serverLabel = new Label("Server");
        serverLabel.getStyleClass().add("section-title");
        Label serverHint = new Label("Where should Wayfar connect?");
        serverHint.getStyleClass().add("muted");
        connectionTypeCombo = new ComboBox<>();
        connectionTypeCombo.getItems().setAll(ConnectionType.values());
        connectionTypeCombo.setMaxWidth(Double.MAX_VALUE);
        connectionTypeCombo.setOnAction(e -> onConnectionTypeChanged());
        connectionTypeNote = new Label();
        connectionTypeNote.getStyleClass().add("connection-type-note");
        hostField = new TextField();
        hostField.setPromptText("hostname or IP address");
        hostField.setPrefColumnCount(30);
        portField = new TextField("22");
        portField.setPrefColumnCount(7);
        HBox hostRow = labelledField("Host name", hostField);
        HBox portRow = labelledField("Port", portField);
        serverGroup.getChildren().addAll(serverLabel, serverHint,
                labelledField("Connection type", connectionTypeCombo), connectionTypeNote, hostRow, portRow);

        // Authentication group
        VBox authGroup = new VBox(12);
        authGroup.getStyleClass().add("section-card");
        authGroupLabel = new Label("Authentication");
        authGroupLabel.getStyleClass().add("section-title");
        authHintLabel = new Label("How should Wayfar authenticate?");
        authHintLabel.getStyleClass().add("muted");
        usernameField = new TextField();
        usernameField.setPromptText("your account name");
        authMethodCombo = new ComboBox<>();
        authMethodCombo.getItems().addAll(AuthMethod.values());
        authMethodCombo.setValue(AuthMethod.PASSWORD);
        authMethodCombo.setMaxWidth(Double.MAX_VALUE);
        authMethodCombo.setOnAction(e -> onAuthMethodChanged());
        storePasswordCheck = new CheckBox("Store encrypted password in profile");
        passwordField = new PasswordField();
        passwordField.setPromptText("Password");
        keyboardInteractiveFallbackCheck = new CheckBox("Enable password over keyboard-interactive fallback");
        elevationCombo = new ComboBox<>();
        elevationCombo.getItems().addAll("None", "sudo", "su");
        elevationCombo.setValue("None");
        authMethodRow = labelledField("Authentication method", authMethodCombo);
        fallbackRow = new HBox(keyboardInteractiveFallbackCheck);
        elevationRow = labelledField("Elevation", elevationCombo);
        authGroup.getChildren().addAll(authGroupLabel, authHintLabel,
                labelledField("Username", usernameField), authMethodRow,
                labelledField("Password", passwordField), storePasswordCheck, fallbackRow, elevationRow);
        onAuthMethodChanged();

        HBox cards = new HBox(16, serverGroup, authGroup);
        cards.getStyleClass().add("connection-cards");
        HBox.setHgrow(serverGroup, Priority.ALWAYS);
        HBox.setHgrow(authGroup, Priority.ALWAYS);
        serverGroup.setMaxWidth(Double.MAX_VALUE);
        authGroup.setMaxWidth(Double.MAX_VALUE);

        Label toolsHeading = new Label("Connection tools");
        toolsHeading.getStyleClass().add("section-title");
        Label toolsHint = new Label("Manage network routing, trusted servers, and SSH keys.");
        toolsHint.getStyleClass().add("muted");
        HBox linksBox = new HBox(8,
                toolButton(Icons.NETWORK, "Proxy settings", this::showProxySettings),
                toolButton(Icons.SHIELD, "Host key manager", this::showHostKeyManager),
                toolButton(Icons.KEY, "Client key manager", this::showClientKeyManager),
                toolButton(Icons.HELP, "Help & shortcuts", () -> ShortcutsDialog.show(stage)));
        linksBox.getStyleClass().add("connection-tools");
        connectionToolsCard = new VBox(8, toolsHeading, toolsHint, linksBox);
        connectionToolsCard.getStyleClass().add("tools-card");

        content.getChildren().addAll(intro, cards, connectionToolsCard);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("login-scroll");
        tab.setContent(scroll);

        return tab;
    }

    private HBox labelledField(String label, Node field) {
        VBox group = new VBox(5, new Label(label), field);
        group.getStyleClass().add("field-group");
        if (field instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        HBox row = new HBox(group);
        HBox.setHgrow(group, Priority.ALWAYS);
        row.getStyleClass().add("field-row");
        return row;
    }

    private Button toolButton(org.kordamp.ikonli.Ikon icon, String text, Runnable action) {
        Button button = new Button(text, Icons.icon(icon, 15));
        button.getStyleClass().add("tool-link");
        button.setOnAction(e -> action.run());
        return button;
    }

    private Tab buildOptionsTab() {
        Tab tab = new Tab("Options");
        tab.setGraphic(Icons.icon(Icons.SETTINGS, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        CheckBox autoReconnect = new CheckBox("Auto-reconnect on connection loss");

        HBox keepaliveBox = new HBox(10);
        keepaliveBox.setAlignment(Pos.CENTER_LEFT);
        Label keepaliveLabel = new Label("Keepalive interval (seconds):");
        Spinner<Integer> keepaliveSpinner = new Spinner<>(0, 300, 30, 10);
        keepaliveSpinner.setEditable(true);
        keepaliveSpinner.setPrefWidth(100);
        keepaliveBox.getChildren().addAll(keepaliveLabel, keepaliveSpinner);

        VBox card = settingsCard("Connection behavior",
                new Label("These settings apply to this saved server profile."),
                autoReconnect, keepaliveBox);
        content.getChildren().add(card);

        tab.setOnSelectionChanged(e -> {
            if (tab.isSelected()) {
                autoReconnect.setSelected(activeProfile.autoReconnect);
                keepaliveSpinner.getValueFactory().setValue(activeProfile.keepaliveSeconds);
            }
        });

        // Bind to active profile
        autoReconnect.selectedProperty().addListener((o, old, val) -> activeProfile.autoReconnect = val);
        keepaliveSpinner.valueProperty().addListener((o, old, val) -> activeProfile.keepaliveSeconds = val);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private Tab buildTerminalTab() {
        Tab tab = new Tab("Terminal settings");
        tab.setGraphic(Icons.icon(Icons.TERMINAL, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        Label summary = new Label("These settings are used when a terminal session is opened.");
        summary.getStyleClass().add("muted");
        TextField fontFamily = new TextField();
        Spinner<Integer> fontSize = new Spinner<>(8, 36, 14);
        Spinner<Integer> scrollback = new Spinner<>(100, 100000, 5000, 500);
        CheckBox copyOnSelect = new CheckBox("Copy selected text automatically");
        CheckBox middlePaste = new CheckBox("Paste on middle click");
        CheckBox safePaste = new CheckBox("Warn before pasting multiple lines");
        CheckBox cursorBlink = new CheckBox("Blink cursor");
        CheckBox bell = new CheckBox("Enable terminal bell");
        ComboBox<String> scheme = new ComboBox<>();
        scheme.getItems().setAll("XTerm", "Light", "Solarized Dark");
        VBox card = settingsCard("Terminal appearance and behavior", summary,
                labelledField("Font family", fontFamily),
                labelledField("Font size", fontSize),
                labelledField("Scrollback lines", scrollback),
                labelledField("Color scheme", scheme),
                copyOnSelect, middlePaste, safePaste, cursorBlink, bell);
        fontFamily.textProperty().addListener((o, old, value) -> activeProfile.terminal.fontFamily = value);
        fontSize.valueProperty().addListener((o, old, value) -> activeProfile.terminal.fontSize = value);
        scrollback.valueProperty().addListener((o, old, value) -> activeProfile.terminal.scrollback = value);
        copyOnSelect.selectedProperty().addListener((o, old, value) -> activeProfile.terminal.copyOnSelect = value);
        middlePaste.selectedProperty().addListener((o, old, value) -> activeProfile.terminal.pasteOnMiddleClick = value);
        safePaste.selectedProperty().addListener((o, old, value) -> activeProfile.terminal.safePasteWarning = value);
        cursorBlink.selectedProperty().addListener((o, old, value) -> activeProfile.terminal.cursorBlink = value);
        bell.selectedProperty().addListener((o, old, value) -> activeProfile.terminal.bell = value);
        scheme.valueProperty().addListener((o, old, value) -> activeProfile.terminal.colorScheme = value);
        tab.setOnSelectionChanged(e -> {
            if (tab.isSelected()) {
                var prefs = activeProfile.terminal;
                fontFamily.setText(prefs.fontFamily);
                fontSize.getValueFactory().setValue(prefs.fontSize);
                scrollback.getValueFactory().setValue(prefs.scrollback);
                copyOnSelect.setSelected(prefs.copyOnSelect);
                middlePaste.setSelected(prefs.pasteOnMiddleClick);
                safePaste.setSelected(prefs.safePasteWarning);
                cursorBlink.setSelected(prefs.cursorBlink);
                bell.setSelected(prefs.bell);
                scheme.setValue(prefs.colorScheme);
            }
        });

        content.getChildren().add(card);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private Tab buildSftpTab() {
        Tab tab = new Tab("SFTP settings");
        tab.setGraphic(Icons.icon(Icons.FOLDER, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        Label summary = new Label("Set the starting folders and transfer defaults for this profile.");
        summary.getStyleClass().add("muted");
        TextField localFolder = new TextField();
        TextField remoteFolder = new TextField();
        TextField editor = new TextField();
        CheckBox restoreFolders = new CheckBox("Restore the last folders used");
        CheckBox hiddenFiles = new CheckBox("Show hidden files");
        CheckBox preserveTimes = new CheckBox("Preserve file modification times");
        ComboBox<africa.jopen.wayfar.profile.OverwritePolicy> overwrite = new ComboBox<>();
        overwrite.getItems().setAll(africa.jopen.wayfar.profile.OverwritePolicy.values());
        ComboBox<africa.jopen.wayfar.profile.TransferMode> transferMode = new ComboBox<>();
        transferMode.getItems().setAll(africa.jopen.wayfar.profile.TransferMode.values());
        Spinner<Integer> parallel = new Spinner<>(1, 16, 2);
        VBox card = settingsCard("SFTP defaults", summary,
                labelledField("Local folder", localFolder),
                labelledField("Remote folder", remoteFolder),
                labelledField("External editor command", editor),
                labelledField("If a file already exists", overwrite),
                labelledField("Transfer mode", transferMode),
                labelledField("Parallel transfers", parallel),
                restoreFolders, hiddenFiles, preserveTimes);
        localFolder.textProperty().addListener((o, old, value) -> activeProfile.sftp.defaultLocalDir = value);
        remoteFolder.textProperty().addListener((o, old, value) -> activeProfile.sftp.defaultRemoteDir = value);
        editor.textProperty().addListener((o, old, value) -> activeProfile.sftp.editorCommand = value);
        overwrite.valueProperty().addListener((o, old, value) -> activeProfile.sftp.overwritePolicy = value);
        transferMode.valueProperty().addListener((o, old, value) -> activeProfile.sftp.transferMode = value);
        parallel.valueProperty().addListener((o, old, value) -> activeProfile.sftp.parallelTransfers = value);
        restoreFolders.selectedProperty().addListener((o, old, value) -> activeProfile.sftp.restoreLastFolders = value);
        hiddenFiles.selectedProperty().addListener((o, old, value) -> activeProfile.sftp.showHiddenFiles = value);
        preserveTimes.selectedProperty().addListener((o, old, value) -> activeProfile.sftp.preserveTimes = value);
        tab.setOnSelectionChanged(e -> {
            if (tab.isSelected()) {
                var prefs = activeProfile.sftp;
                localFolder.setText(prefs.defaultLocalDir);
                remoteFolder.setText(prefs.defaultRemoteDir);
                editor.setText(prefs.editorCommand);
                overwrite.setValue(prefs.overwritePolicy);
                transferMode.setValue(prefs.transferMode);
                parallel.getValueFactory().setValue(prefs.parallelTransfers);
                restoreFolders.setSelected(prefs.restoreLastFolders);
                hiddenFiles.setSelected(prefs.showHiddenFiles);
                preserveTimes.setSelected(prefs.preserveTimes);
            }
        });

        content.getChildren().add(card);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private VBox settingsCard(String title, Node... controls) {
        VBox card = new VBox(12);
        card.getStyleClass().add("section-card");
        Label heading = new Label(title);
        heading.getStyleClass().add("section-title");
        card.getChildren().add(heading);
        card.getChildren().addAll(controls);
        return card;
    }

    private Tab buildNotesTab() {
        Tab tab = new Tab("Notes");
        tab.setGraphic(Icons.icon(Icons.EDIT, 16));

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));

        notesArea = new TextArea();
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

        Label version = new Label("Version " + africa.jopen.wayfar.WayfarApp.version());
        Label description = new Label("Modern SSH and SFTP client");
        Label copyright = new Label("© 2026");

        content.getChildren().addAll(appName, version, description, copyright);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        tab.setContent(scroll);

        return tab;
    }

    private VBox buildBottomPane() {
        VBox bottom = new VBox(8);
        bottom.setPadding(new Insets(8, 20, 12, 20));
        bottom.getStyleClass().add("bottom-pane");

        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.setWrapText(true);
        logArea.setPrefRowCount(4);
        logArea.setPrefHeight(98);
        logArea.getStyleClass().add("connection-log");
        logPane = new TitledPane("Connection activity", logArea);
        logPane.setExpanded(false);
        logPane.setVisible(false);
        logPane.setManaged(false);
        logPane.getStyleClass().add("activity-pane");

        HBox buttonBox = new HBox(8);
        buttonBox.setAlignment(Pos.CENTER_LEFT);
        connectionStateDot = new Circle(5, Color.web("#94a3b8"));
        connectionStateLabel = new Label("Not connected");
        connectionStateLabel.getStyleClass().add("connection-state");
        HBox state = new HBox(8, connectionStateDot, connectionStateLabel);
        state.setAlignment(Pos.CENTER_LEFT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        terminalBtn = new Button("Terminal", Icons.icon(Icons.TERMINAL, 15));
        terminalBtn.getStyleClass().add("secondary-action");
        terminalBtn.setOnAction(e -> openTerminal());
        terminalBtn.setVisible(false);
        terminalBtn.setManaged(false);

        sftpBtn = new Button("SFTP files", Icons.icon(Icons.FOLDER_OPEN, 15));
        sftpBtn.getStyleClass().add("secondary-action");
        sftpBtn.setOnAction(e -> openSftp());
        sftpBtn.setVisible(false);
        sftpBtn.setManaged(false);

        loginBtn = new Button("Login");
        loginBtn.setGraphic(Icons.icon(Icons.CONNECT, 16));
        loginBtn.getStyleClass().add("primary-action");
        loginBtn.setOnAction(e -> toggleLogin());

        exitBtn = new Button("Exit");
        exitBtn.setGraphic(Icons.icon(Icons.CLOSE, 16));
        exitBtn.setOnAction(e -> runtime.shutdown());

        buttonBox.getChildren().addAll(state, spacer, terminalBtn, sftpBtn, loginBtn, exitBtn);

        bottom.getChildren().addAll(logPane, buttonBox);

        return bottom;
    }

    private void loadProfileToUI() {
        if (activeProfile == null) return;

        // Update header
        connectionTypeCombo.setValue(activeProfile.connectionType == null
                ? ConnectionType.SSH : activeProfile.connectionType);
        updateProfileSummary();
        stage.setTitle(activeProfile.windowTitle(activeProfile.connectionType == ConnectionType.FTP
                ? "FTP Client" : "SSH Client"));
        terminalBtn.setVisible(isLoggedIn);
        terminalBtn.setManaged(isLoggedIn);
        sftpBtn.setVisible(isLoggedIn);
        sftpBtn.setManaged(isLoggedIn);

        // Load server fields
        hostField.setText(activeProfile.host);
        portField.setText(String.valueOf(activeProfile.port));
        usernameField.setText(activeProfile.username);
        updateConnectionTypeControls();
        authMethodCombo.setValue(activeProfile.authMethod);
        storePasswordCheck.setSelected(activeProfile.storePassword);
        keyboardInteractiveFallbackCheck.setSelected(activeProfile.keyboardInteractiveFallback);
        elevationCombo.setValue(activeProfile.elevation == null ? "None" : activeProfile.elevation);
        notesArea.setText(activeProfile.notes == null ? "" : activeProfile.notes);
        passwordField.clear();

        // Load password if stored
        if (activeProfile.storePassword && secrets != null) {
            String storedPassword = secrets.getSecret(secrets.passwordKey(activeProfile));
            if (storedPassword != null) {
                passwordField.setText(storedPassword);
            }
        }
        if (secrets != null) {
            activeProfile.keyPassphrase = secrets.getSecret(secrets.keyPassphraseKey(activeProfile));
            if (activeProfile.proxy != null) {
                activeProfile.proxy.password = secrets.getSecret(secrets.proxyPasswordKey(activeProfile));
            }
        }

        // Clear connection log
        logArea.clear();
        connectionStateLabel.setText(isLoggedIn ? "Connected to " + activeProfile.target() : "Not connected");
        connectionStateDot.setFill(Color.web(isLoggedIn ? "#22c55e" : "#94a3b8"));
        logPane.setVisible(isLoggedIn);
        logPane.setManaged(isLoggedIn);
        logPane.setExpanded(false);
        profilePicker.setButtonCell(profileCell());
    }

    private void updateProfileSummary() {
        ConnectionType type = activeProfile.connectionType == null ? ConnectionType.SSH : activeProfile.connectionType;
        profileHeader.setText("Profile: " + activeProfile.name + "  ·  " + type.label());
        String host = activeProfile.host == null || activeProfile.host.isBlank()
                ? "Not configured" : activeProfile.target();
        String lastConnected = activeProfile.lastConnectedAt == null ? "Never connected"
                : "Last connected " + java.time.format.DateTimeFormatter.ofPattern("MMM d, HH:mm")
                        .withZone(java.time.ZoneId.systemDefault()).format(activeProfile.lastConnectedAt);
        profileSubtitle.setText(host + "  ·  " + lastConnected);
        try {
            profileColorDot.setFill(Color.web(activeProfile.colorTag == null ? "#4f8cff" : activeProfile.colorTag));
        } catch (IllegalArgumentException ignored) {
            profileColorDot.setFill(Color.web("#4f8cff"));
        }
    }

    private void onConnectionTypeChanged() {
        if (activeProfile == null || connectionTypeCombo.getValue() == null) return;
        ConnectionType previous = activeProfile.connectionType == null ? ConnectionType.SSH : activeProfile.connectionType;
        ConnectionType selected = connectionTypeCombo.getValue();
        if (previous != selected && portField != null) {
            String currentPort = portField.getText().trim();
            if (currentPort.equals(Integer.toString(previous.defaultPort()))) {
                portField.setText(Integer.toString(selected.defaultPort()));
            }
        }
        activeProfile.connectionType = selected;
        if (connectionTypeNote != null) updateConnectionTypeControls();
        updateProfileSummary();
        if (stage != null) stage.setTitle(activeProfile.windowTitle(
                selected == ConnectionType.FTP ? "FTP Client" : "SSH Client"));
    }

    private void updateConnectionTypeControls() {
        boolean ftp = activeProfile.connectionType == ConnectionType.FTP;
        loginSubtitle.setText(ftp
                ? "FTP-only profile selected: this connection will not use SSH."
                : "Choose a saved profile or enter the SSH connection details.");
        authHintLabel.setText(ftp
                ? "FTP server login credentials."
                : "How should Wayfar authenticate?");
        authGroupLabel.setText(ftp ? "FTP credentials" : "Authentication");
        connectionTypeNote.setText(ftp
                ? "FTP only: this profile connects directly to FTP. SSH is never used for this profile."
                : "SSH profile: terminal and file transfer use SSH and SFTP.");
        authMethodRow.setVisible(!ftp);
        authMethodRow.setManaged(!ftp);
        fallbackRow.setVisible(!ftp);
        fallbackRow.setManaged(!ftp);
        elevationRow.setVisible(!ftp);
        elevationRow.setManaged(!ftp);
        connectionToolsCard.setVisible(!ftp);
        connectionToolsCard.setManaged(!ftp);
        if (tabs != null && tabs.getTabs().size() > 3) {
            for (int index : new int[]{2, 3}) {
                Tab sshTab = tabs.getTabs().get(index);
                sshTab.setDisable(ftp);
                sshTab.setTooltip(ftp ? new Tooltip("This screen is for SSH profiles.") : null);
            }
        }
        loginBtn.setText(ftp && !isLoggedIn ? "Connect (FTP)" : isLoggedIn ? "Log out" : "Login");
        loginBtn.setTooltip(ftp && !isLoggedIn ? new Tooltip("Connect directly to this FTP server.") : null);
        if (profilePicker != null) {
            profilePicker.setCellFactory(list -> profileCell());
            profilePicker.setButtonCell(profileCell());
        }
        onAuthMethodChanged();
    }

    private void saveProfileToModel() {
        activeProfile.connectionType = connectionTypeCombo.getValue() == null
                ? ConnectionType.SSH : connectionTypeCombo.getValue();
        activeProfile.host = hostField.getText().trim();
        try {
            activeProfile.port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            activeProfile.port = activeProfile.connectionType.defaultPort();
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

        if (activeProfile.connectionType == ConnectionType.FTP) {
            connectFtp();
            return;
        }

        // Create session manager
        sessionManager = new SessionManager(
            activeProfile,
            settings,
            connectionLog,
            knownHosts,
            secrets,
            FxPrompts.hostKeyPrompter(() -> stage),
            FxPrompts.interactivePrompt(() -> stage, activeProfile.username)
        );

        // Bind log to UI
        connectionLog.entries().addListener((javafx.collections.ListChangeListener<? super africa.jopen.wayfar.session.LogEntry>) change -> Fx.run(this::updateLogDisplay));

        // Connect in background
        loginBtn.setDisable(true);
        loginBtn.setText("Connecting...");
        connectionStateLabel.setText("Connecting to " + activeProfile.target());
        connectionStateDot.setFill(Color.web("#f59e0b"));
        showConnectionActivity(true);

        sessionManager.connect().whenComplete((result, error) -> {
            Fx.run(() -> {
                if (error != null) {
                    loginBtn.setDisable(false);
                    loginBtn.setText("Login");
                    loginBtn.setGraphic(Icons.icon(Icons.CONNECT, 16));
                    connectionStateLabel.setText("Connection failed");
                    connectionStateDot.setFill(Color.web("#ef4444"));
                    String message = SessionManager.friendly(error, activeProfile.target());
                    Dialogs.error(stage, "Connection Failed", message, error);
                } else {
                    onLoginSuccess();
                }
            });
        });
    }

    private void connectFtp() {
        if (!Dialogs.confirm(stage, "Standard FTP is unencrypted",
                "FTP sends your username, password, and files without encryption. Use this only on a trusted network or with a server you trust. Connect to "
                        + activeProfile.target() + "?")) return;
        ftpSessionManager = new FtpSessionManager(activeProfile);
        loginBtn.setDisable(true);
        loginBtn.setText("Connecting...");
        connectionStateLabel.setText("Connecting to FTP server " + activeProfile.target());
        connectionStateDot.setFill(Color.web("#f59e0b"));
        showConnectionActivity(true);
        ftpSessionManager.connect().whenComplete((result, error) -> Fx.run(() -> {
            if (error != null) {
                ftpSessionManager.close();
                ftpSessionManager = null;
                loginBtn.setDisable(false);
                loginBtn.setGraphic(Icons.icon(Icons.CONNECT, 16));
                updateConnectionTypeControls();
                connectionStateLabel.setText("FTP connection failed");
                connectionStateDot.setFill(Color.web("#ef4444"));
                Dialogs.error(stage, "FTP connection failed",
                        "Wayfar could not connect to the FTP server. Check the host, port, credentials, and server FTP settings.", error);
            } else {
                onLoginSuccess();
            }
        }));
    }

    private void onLoginSuccess() {
        isLoggedIn = true;
        loginBtn.setText("Log out");
        loginBtn.setGraphic(Icons.icon(Icons.LOGOUT, 16));
        loginBtn.setDisable(false);

        boolean ftp = activeProfile.connectionType == ConnectionType.FTP;
        terminalBtn.setVisible(!ftp);
        terminalBtn.setManaged(!ftp);
        sftpBtn.setVisible(true);
        sftpBtn.setManaged(true);
        sftpBtn.setText(ftp ? "FTP files" : "SFTP files");
        connectionStateLabel.setText("Connected to " + activeProfile.target() + (ftp ? " (FTP)" : " (SSH)"));
        connectionStateDot.setFill(Color.web("#22c55e"));
        showConnectionActivity(true);

        // Update last connected time
        activeProfile.lastConnectedAt = java.time.Instant.now();
        profileStore.save(activeProfile);
        updateProfileSummary();
    }

    private void logout() {
        SessionManager closingSession=sessionManager;
        try {
            saveProfileToModel();
            profileStore.save(activeProfile);
            settings.lastProfileId=activeProfile.id;
            settings.save();
        } catch(RuntimeException error) {
            Dialogs.error(stage,"Could not save profile state",
                    "Wayfar could not save the latest profile settings before logout.",error);
        }
        closeSessionWindows(true);
        if(closingSession!=null) {
            africa.jopen.wayfar.edit.RemoteEditSession.discardFor(closingSession);
            closingSession.disconnect();
        }
        sessionManager = null;
        if (ftpSessionManager != null) {
            ftpSessionManager.close();
            ftpSessionManager = null;
        }

        isLoggedIn = false;
        loginBtn.setText("Login");
        loginBtn.setGraphic(Icons.icon(Icons.CONNECT, 16));
        updateConnectionTypeControls();
        terminalBtn.setVisible(false);
        terminalBtn.setManaged(false);
        sftpBtn.setVisible(false);
        sftpBtn.setManaged(false);
        sftpBtn.setText(activeProfile.connectionType == ConnectionType.FTP ? "FTP files" : "SFTP files");
        connectionStateLabel.setText("Not connected");
        connectionStateDot.setFill(Color.web("#94a3b8"));
        logPane.setExpanded(false);
        logPane.setVisible(false);
        logPane.setManaged(false);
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
        if (!connectionLog.entries().isEmpty()) {
            showConnectionActivity(true);
        }
    }

    private void showConnectionActivity(boolean expand) {
        logPane.setVisible(true);
        logPane.setManaged(true);
        if (expand) {
            logPane.setExpanded(true);
        }
    }

    private void onAuthMethodChanged() {
        AuthMethod method = authMethodCombo.getValue();
        boolean ftp = activeProfile != null && activeProfile.connectionType == ConnectionType.FTP;
        boolean needsPassword = ftp || method == AuthMethod.PASSWORD || method == AuthMethod.KEYBOARD_INTERACTIVE;
        passwordField.getParent().setVisible(needsPassword);
        passwordField.getParent().setManaged(needsPassword);
        storePasswordCheck.setVisible(needsPassword);
        storePasswordCheck.setManaged(needsPassword);
        keyboardInteractiveFallbackCheck.setVisible(method == AuthMethod.PASSWORD);
        keyboardInteractiveFallbackCheck.setManaged(method == AuthMethod.PASSWORD);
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

        saveProfileToModel();
        profileStore.save(activeProfile);
        activeProfile = newProfile;
        connectionLog = new ConnectionLog();
        loadProfileToUI();
    }

    private void newProfile() {
        if (isLoggedIn) {
            Dialogs.warn(stage, "Disconnect before creating a profile",
                    "Log out from the current server before switching to a new profile.");
            return;
        }
        saveProfileToModel();
        profileStore.save(activeProfile);
        String name = FxPrompts.textInput("New Profile", "Name for this profile:", "New profile");
        if (name == null || name.isBlank()) return;
        name = name.trim();
        if (hasProfileName(name)) {
            Dialogs.warn(stage, "Name already in use", "Choose a unique profile name.");
            return;
        }
        Profile created = Profile.createDefault(name);
        profileStore.save(created);
        profilePicker.getItems().add(created);
        profilePicker.setValue(created);
    }

    private void deleteProfile() {
        if (profilePicker.getItems().size() <= 1) {
            Dialogs.warn(stage, "Keep one profile", "Wayfar needs at least one saved profile.");
            return;
        }
        if (isLoggedIn) {
            Dialogs.warn(stage, "Disconnect before deleting a profile",
                    "Log out from the current server before deleting its profile.");
            return;
        }
        if (!Dialogs.confirm(stage, "Delete profile?",
                "Delete the saved profile ‘" + activeProfile.name + "’? This cannot be undone.")) {
            return;
        }
        profileStore.delete(activeProfile.id);
        profilePicker.getItems().remove(activeProfile);
        activeProfile = profilePicker.getItems().get(0);
        profilePicker.setValue(activeProfile);
        loadProfileToUI();
    }

    private void saveProfile() {
        saveProfileToModel();
        if (!passwordField.getText().isBlank()) {
            activeProfile.storePassword = true;
            storePasswordCheck.setSelected(true);
        }
        if (activeProfile.storePassword && !passwordField.getText().isEmpty())
            secrets.setSecret(secrets.passwordKey(activeProfile), passwordField.getText());
        if (activeProfile.keyPassphrase != null && !activeProfile.keyPassphrase.isBlank())
            secrets.setSecret(secrets.keyPassphraseKey(activeProfile), activeProfile.keyPassphrase);
        profileStore.save(activeProfile);
        Profile snapshot = activeProfile.copy();
        snapshot.id = activeProfile.id;
        snapshot.storePassword = activeProfile.storePassword;
        snapshot.password = passwordField.getText();
        snapshot.keyPassphrase = activeProfile.keyPassphrase;
        snapshot.proxy.password = activeProfile.proxy == null ? "" : activeProfile.proxy.password;
        Thread.ofVirtual().name("save-wayfar-profile").start(() -> {
            try {
                String proxyPassword = snapshot.proxy.password;
                if ((proxyPassword == null || proxyPassword.isBlank()) && snapshot.proxy.useAuthentication)
                    proxyPassword = secrets.getSecret(secrets.proxyPasswordKey(snapshot));
                var file = SecureProfileFile.save(AppPaths.defaultPaths().profileFilesDir(), snapshot,
                        snapshot.password, snapshot.keyPassphrase, proxyPassword, secrets);
                Platform.runLater(() -> Toasts.show("Encrypted profile saved: " + file));
            } catch (Exception error) {
                Platform.runLater(() -> Dialogs.error(stage, "Profile save failed",
                        "Could not create the encrypted .wayfar profile. Check credential-store access and try again.", error));
            }
        });
        Toasts.show("Profile saved: " + activeProfile.name);
    }

    private void importSecureProfile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open encrypted Wayfar profile");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Wayfar profiles", "*.wayfar"));
        java.io.File selected = chooser.showOpenDialog(stage);
        if (selected == null) return;
        Thread.ofVirtual().name("open-wayfar-profile").start(() -> {
            try {
                SecureProfileFile.Contents content = SecureProfileFile.load(selected.toPath(), secrets);
                Profile imported = content.profile;
                imported.id = java.util.UUID.randomUUID().toString();
                imported.password = content.password;
                imported.keyPassphrase = content.keyPassphrase;
                imported.storePassword = content.password != null && !content.password.isBlank();
                if (imported.proxy != null) imported.proxy.password = content.proxyPassword;
                if (imported.storePassword) secrets.setSecret(secrets.passwordKey(imported), content.password);
                if (content.keyPassphrase != null && !content.keyPassphrase.isBlank())
                    secrets.setSecret(secrets.keyPassphraseKey(imported), content.keyPassphrase);
                if (imported.proxy != null && content.proxyPassword != null && !content.proxyPassword.isBlank())
                    secrets.setSecret(secrets.proxyPasswordKey(imported), content.proxyPassword);
                Platform.runLater(() -> {
                    profileStore.add(imported);
                    profilePicker.getItems().setAll(profileStore.loadAll());
                    Profile saved = profileStore.findById(imported.id).orElse(imported);
                    profilePicker.setValue(saved);
                    switchProfile(saved);
                    Toasts.show("Opened profile: " + saved.name);
                });
            } catch (Exception error) {
                Platform.runLater(() -> Dialogs.error(stage, "Could not open .wayfar profile",
                        "This file is encrypted for a different Wayfar credential store, or its contents are damaged.", error));
            }
        });
    }

    private boolean hasProfileName(String name) {
        return profilePicker.getItems().stream().anyMatch(profile ->
                profile.name != null && profile.name.equalsIgnoreCase(name));
    }

    private void saveProfileAs() {
        if (isLoggedIn) {
            Dialogs.warn(stage, "Disconnect before duplicating a profile",
                    "Log out from the current server before switching to a copied profile.");
            return;
        }
        saveProfileToModel();
        String newName = FxPrompts.textInput("Duplicate Profile", "Name for the new profile:", activeProfile.name + " copy");
        if (newName == null || newName.isBlank()) return;
        Profile copy = activeProfile.copy();
        copy.name = newName.trim();
        copy.password = activeProfile.password;
        copy.keyPassphrase = activeProfile.keyPassphrase;
        copy.storePassword = !passwordField.getText().isBlank();
        copy.proxy.password = activeProfile.proxy == null ? "" : activeProfile.proxy.password;
        profileStore.save(copy);
        if (copy.storePassword) secrets.setSecret(secrets.passwordKey(copy), passwordField.getText());
        if (copy.keyPassphrase != null && !copy.keyPassphrase.isBlank())
            secrets.setSecret(secrets.keyPassphraseKey(copy), copy.keyPassphrase);
        if (copy.proxy.useAuthentication && copy.proxy.password != null && !copy.proxy.password.isBlank())
            secrets.setSecret(secrets.proxyPasswordKey(copy), copy.proxy.password);
        profilePicker.getItems().add(copy);
        profilePicker.setValue(copy);
        saveProfile();
        Toasts.show("Profile duplicated: " + copy.name);
    }

    private void openTerminal() {
        if (!isLoggedIn || sessionManager == null || activeProfile.connectionType == ConnectionType.FTP) {
            Dialogs.warn(stage, "Not connected", "Log in before opening a terminal session.");
            return;
        }
        Stage window = TerminalWindow.open(sessionManager, activeProfile.terminal, this::openTerminal, null);
        registerSessionWindow(window);
        raiseWindow(window);
    }

    private void openSftp() {
        if (activeProfile.connectionType == ConnectionType.FTP) {
            if (!isLoggedIn || ftpSessionManager == null) {
                Dialogs.warn(stage, "Not connected", "Connect to the FTP server before opening its file browser.");
                return;
            }
            if (ftpWindow != null && ftpWindow.isShowing()) {
                raiseWindow(ftpWindow);
                return;
            }
            Stage window = FtpWindow.open(ftpSessionManager, activeProfile);
            ftpWindow = window;
            registerSessionWindow(window);
            raiseWindow(window);
            return;
        }
        if (!isLoggedIn || sessionManager == null) {
            Dialogs.warn(stage, "Not connected", "Log in before opening the SFTP file browser.");
            return;
        }
        if (sftpWindow != null && sftpWindow.isShowing()) {
            raiseWindow(sftpWindow);
            return;
        }
        Stage window = SftpWindow.open(sessionManager, activeProfile, settings,
                this::openTerminalAtRemotePath);
        sftpWindow = window;
        registerSessionWindow(window);
        raiseWindow(window);
    }

    private void openTerminalAtRemotePath(String remotePath) {
        if (!isLoggedIn || sessionManager == null || activeProfile.connectionType == ConnectionType.FTP) {
            Dialogs.warn(stage, "Terminal unavailable", "Connect with SSH to open a remote terminal.");
            return;
        }
        Stage window = TerminalWindow.open(sessionManager, activeProfile.terminal, this::openTerminal, remotePath);
        registerSessionWindow(window);
        raiseWindow(window);
    }

    /** Track a terminal or file browser window so it can be raised from the Windows menu. */
    private void registerSessionWindow(Stage window) {
        sessionWindows.add(window);
        window.setOnHidden(e -> {
            sessionWindows.remove(window);
            if (sftpWindow == window) sftpWindow = null;
            if (ftpWindow == window) ftpWindow = null;
        });
        if (window.getScene() != null) installWindowShortcuts(window.getScene());
    }

    private void raiseWindow(Window window) {
        if (!(window instanceof Stage sessionStage)) return;
        sessionStage.setIconified(false);
        sessionStage.toFront();
        sessionStage.requestFocus();
    }

    private void focusMainWindow() {
        stage.setIconified(false);
        stage.show();
        raiseWindow(stage);
    }

    private void cycleSessionWindows() {
        List<Window> order = new ArrayList<>();
        order.add(stage);
        for (Stage window : sessionWindows) if (window.isShowing()) order.add(window);
        if (order.size() <= 1) {
            focusMainWindow();
            return;
        }
        Window focused = Window.getWindows().stream().filter(Window::isFocused).findFirst().orElse(null);
        int index = order.indexOf(focused);
        raiseWindow(order.get((index + 1) % order.size()));
    }

    private void installWindowShortcuts(javafx.scene.Scene scene) {
        KeyCombination cycle = new KeyCodeCombination(KeyCode.BACK_QUOTE, KeyCombination.SHORTCUT_DOWN);
        scene.getAccelerators().put(cycle, this::cycleSessionWindows);
    }

    private void rebuildWindowsMenu() {
        if (windowsMenuButton == null) return;
        windowsMenuButton.getItems().clear();

        MenuItem main = new MenuItem("Main window", Icons.icon(Icons.HOME, 14));
        main.setOnAction(e -> focusMainWindow());
        windowsMenuButton.getItems().add(main);
        windowsMenuButton.getItems().add(new SeparatorMenuItem());

        List<Stage> openWindows = sessionWindows.stream().filter(Stage::isShowing).toList();
        if (openWindows.isEmpty()) {
            MenuItem none = new MenuItem("No terminal or file windows open");
            none.setDisable(true);
            windowsMenuButton.getItems().add(none);
        } else {
            for (Stage window : openWindows) {
                MenuItem item = new MenuItem(window.getTitle(), Icons.icon(iconForWindow(window), 14));
                item.setOnAction(e -> raiseWindow(window));
                windowsMenuButton.getItems().add(item);
            }
            windowsMenuButton.getItems().add(new SeparatorMenuItem());
            MenuItem cycle = new MenuItem("Cycle open windows", Icons.icon(Icons.REFRESH, 14));
            cycle.setAccelerator(new KeyCodeCombination(KeyCode.BACK_QUOTE, KeyCombination.SHORTCUT_DOWN));
            cycle.setOnAction(e -> cycleSessionWindows());
            windowsMenuButton.getItems().add(cycle);
            MenuItem closeAll = new MenuItem("Close all terminal and file windows", Icons.icon(Icons.CLOSE, 14));
            closeAll.setOnAction(e -> closeSessionWindows());
            windowsMenuButton.getItems().add(closeAll);
        }
    }

    private static Ikon iconForWindow(Stage window) {
        String title = window.getTitle() == null ? "" : window.getTitle();
        return title.startsWith("Terminal") ? Icons.TERMINAL : Icons.FOLDER_OPEN;
    }

    private void showProfileSettings() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Profile Settings");
        dialog.setHeaderText("Organize and identify this connection profile.");
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CANCEL, save);

        TextField name = new TextField(activeProfile.name);
        TextField group = new TextField(activeProfile.group);
        CheckBox favorite = new CheckBox("Add to favorites");
        favorite.setSelected(activeProfile.favorite);
        javafx.scene.control.ColorPicker color = new javafx.scene.control.ColorPicker();
        try {
            color.setValue(Color.web(activeProfile.colorTag));
        } catch (IllegalArgumentException ignored) {
            color.setValue(Color.web("#4f8cff"));
        }
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(12);
        form.setPadding(new Insets(12));
        form.add(new Label("Profile name"), 0, 0);
        form.add(name, 1, 0);
        form.add(new Label("Group"), 0, 1);
        form.add(group, 1, 1);
        form.add(new Label("Color"), 0, 2);
        form.add(color, 1, 2);
        form.add(favorite, 1, 3);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().setMinWidth(420);
        dialog.setResultConverter(button -> button);

        if (dialog.showAndWait().orElse(ButtonType.CANCEL) == save) {
            if (name.getText().isBlank()) {
                Dialogs.warn(stage, "Profile name required", "Enter a name for this profile.");
                return;
            }
            boolean duplicateName = profilePicker.getItems().stream().anyMatch(profile ->
                    !profile.id.equals(activeProfile.id)
                            && profile.name.equalsIgnoreCase(name.getText().trim()));
            if (duplicateName) {
                Dialogs.warn(stage, "Name already in use", "Choose a unique profile name.");
                return;
            }
            saveProfileToModel();
            activeProfile.name = name.getText().trim();
            activeProfile.group = group.getText().trim();
            activeProfile.favorite = favorite.isSelected();
            activeProfile.colorTag = color.getValue().toString();
            profileStore.save(activeProfile);
            updateProfileSummary();
            profilePicker.setButtonCell(profileCell());
            stage.setTitle(activeProfile.windowTitle(activeProfile.connectionType == ConnectionType.FTP
                    ? "FTP Client" : "SSH Client"));
        }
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
        if(shuttingDown)return;
        shuttingDown=true;
        try {
            if(stage!=null&&stage.getWidth()>0&&stage.getHeight()>0)
                settings.mainWindowBounds=new WindowBoundsData(stage.getX(),stage.getY(),stage.getWidth(),stage.getHeight());
            if(activeProfile!=null) {
                saveProfileToModel();
                profileStore.save(activeProfile);
                settings.lastProfileId=activeProfile.id;
            }
            settings.save();
        } catch(RuntimeException error) {
            // Continue teardown even if a local state write fails.
        }
        closeSessionWindows(true);
        africa.jopen.wayfar.edit.RemoteEditSession.closeAll();
        if (sessionManager != null) {
            africa.jopen.wayfar.edit.RemoteEditSession.discardFor(sessionManager);
            sessionManager.shutdown();
            sessionManager=null;
        }
        if (ftpSessionManager != null) {
            ftpSessionManager.close();
            ftpSessionManager = null;
        }
    }

    private void closeSessionWindows() {
        closeSessionWindows(false);
    }

    /** Close tracked session windows. Forced closes skip the active-transfer prompt. */
    private void closeSessionWindows(boolean force) {
        for (Stage window : List.copyOf(sessionWindows)) {
            if (force) window.getProperties().put(SftpWindow.FORCE_CLOSE_KEY, Boolean.TRUE);
            try {
                window.close();
            } catch (RuntimeException ignored) {
                // Continue closing the remaining windows.
            }
            if (!window.isShowing()) sessionWindows.remove(window);
        }
    }

    public Stage stage() {
        return stage;
    }

    public SessionManager sessionManager() {
        return sessionManager;
    }
}
