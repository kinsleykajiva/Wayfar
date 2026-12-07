package africa.jopen.wayfar.ui;

import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignB;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignE;
import org.kordamp.ikonli.materialdesign2.MaterialDesignF;
import org.kordamp.ikonli.materialdesign2.MaterialDesignH;
import org.kordamp.ikonli.materialdesign2.MaterialDesignI;
import org.kordamp.ikonli.materialdesign2.MaterialDesignK;
import org.kordamp.ikonli.materialdesign2.MaterialDesignL;
import org.kordamp.ikonli.materialdesign2.MaterialDesignM;
import org.kordamp.ikonli.materialdesign2.MaterialDesignN;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;
import org.kordamp.ikonli.materialdesign2.MaterialDesignR;
import org.kordamp.ikonli.materialdesign2.MaterialDesignS;
import org.kordamp.ikonli.materialdesign2.MaterialDesignT;
import org.kordamp.ikonli.materialdesign2.MaterialDesignU;
import org.kordamp.ikonli.materialdesign2.MaterialDesignW;
import org.kordamp.ikonli.materialdesign2.MaterialDesignV;

/** Icon factory and icon-button helpers. */
public final class Icons {
    private Icons() {
    }

    public static FontIcon icon(Ikon ikon, int size) {
        FontIcon icon = FontIcon.of(ikon, size);
        icon.getStyleClass().add("wayfar-icon");
        return icon;
    }

    public static FontIcon icon(Ikon ikon, int size, Color color) {
        FontIcon icon = icon(ikon, size);
        icon.setIconColor(color);
        return icon;
    }

    public static Button button(Ikon ikon, String tooltip, Runnable action) {
        Button b = new Button();
        b.setGraphic(icon(ikon, 17));
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.getStyleClass().add("icon-button");
        b.setTooltip(new Tooltip(tooltip));
        b.setAccessibleText(tooltip);
        if (action != null) {
            b.setOnAction(e -> action.run());
        }
        return b;
    }

    public static ToggleButton toggle(Ikon ikon, String tooltip) {
        ToggleButton b = new ToggleButton();
        b.setGraphic(icon(ikon, 17));
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.getStyleClass().add("icon-button");
        b.setTooltip(new Tooltip(tooltip));
        b.setAccessibleText(tooltip);
        return b;
    }

    public static Button labelled(Ikon ikon, String text) {
        Button b = new Button(text, icon(ikon, 16));
        b.getStyleClass().add("labelled-button");
        return b;
    }

    // Common icon aliases used throughout the UI.
    public static final Ikon CONNECT = MaterialDesignL.LAN_CONNECT;
    public static final Ikon DISCONNECT = MaterialDesignL.LAN_DISCONNECT;
    public static final Ikon TERMINAL = MaterialDesignC.CONSOLE;
    public static final Ikon SERVER = MaterialDesignS.SERVER;
    public static final Ikon SETTINGS = MaterialDesignC.COG;
    public static final Ikon FOLDER = MaterialDesignF.FOLDER;
    public static final Ikon FOLDER_OPEN = MaterialDesignF.FOLDER_OPEN;
    public static final Ikon FILE = MaterialDesignF.FILE;
    public static final Ikon ARCHIVE = MaterialDesignF.FOLDER_ZIP;
    public static final Ikon AUDIO = MaterialDesignM.MUSIC;
    public static final Ikon VIDEO = MaterialDesignV.VIDEO;
    public static final Ikon PACKAGE = MaterialDesignP.PACKAGE_VARIANT;
    public static final Ikon DATABASE = MaterialDesignD.DATABASE;
    public static final Ikon CONFIG = MaterialDesignC.COG_OUTLINE;
    public static final Ikon FILE_IMAGE = MaterialDesignF.FILE_IMAGE;
    public static final Ikon FILE_CODE = MaterialDesignF.FILE_CODE;
    public static final Ikon FILE_DOCUMENT_ICON = MaterialDesignF.FILE_DOCUMENT;
    public static final Ikon FILE_LINK = MaterialDesignL.LINK;
    public static final Ikon UPLOAD = MaterialDesignU.UPLOAD;
    public static final Ikon DOWNLOAD = MaterialDesignD.DOWNLOAD;
    public static final Ikon REFRESH = MaterialDesignR.REFRESH;
    public static final Ikon PLUS = MaterialDesignP.PLUS;
    public static final Ikon DELETE = MaterialDesignD.DELETE;
    public static final Ikon EDIT = MaterialDesignP.PENCIL;
    public static final Ikon SAVE = MaterialDesignC.CONTENT_SAVE;
    public static final Ikon SAVE_AS = MaterialDesignC.CONTENT_SAVE_MOVE;
    public static final Ikon DUPLICATE = MaterialDesignC.CONTENT_DUPLICATE;
    public static final Ikon COPY = MaterialDesignC.CONTENT_COPY;
    public static final Ikon PASTE = MaterialDesignC.CONTENT_PASTE;
    public static final Ikon CLOSE = MaterialDesignC.CLOSE;
    public static final Ikon CHECK = MaterialDesignC.CHECK_CIRCLE;
    public static final Ikon INFO = MaterialDesignI.INFORMATION;
    public static final Ikon WARN = MaterialDesignA.ALERT;
    public static final Ikon ERROR = MaterialDesignA.ALERT_CIRCLE;
    public static final Ikon BACK = MaterialDesignC.CHEVRON_LEFT;
    public static final Ikon FORWARD = MaterialDesignC.CHEVRON_RIGHT;
    public static final Ikon UP = MaterialDesignC.CHEVRON_UP;
    public static final Ikon HOME = MaterialDesignH.HOME;
    public static final Ikon BOOKMARK = MaterialDesignB.BOOKMARK;
    public static final Ikon SEARCH = MaterialDesignM.MAGNIFY;
    public static final Ikon KEY = MaterialDesignK.KEY;
    public static final Ikon SHIELD = MaterialDesignS.SHIELD_KEY;
    public static final Ikon LOCK = MaterialDesignL.LOCK;
    public static final Ikon EYE = MaterialDesignE.EYE;
    public static final Ikon EYE_OFF = MaterialDesignE.EYE_OFF;
    public static final Ikon PLAY = MaterialDesignP.PLAY;
    public static final Ikon PAUSE = MaterialDesignP.PAUSE;
    public static final Ikon STOP = MaterialDesignS.STOP;
    public static final Ikon RELOAD = MaterialDesignR.RESTART;
    public static final Ikon POWER = MaterialDesignP.POWER;
    public static final Ikon LOGOUT = MaterialDesignL.LOGOUT;
    public static final Ikon ACCOUNT = MaterialDesignA.ACCOUNT;
    public static final Ikon ACCOUNT_KEY = MaterialDesignA.ACCOUNT_KEY;
    public static final Ikon TRASH = MaterialDesignT.TRASH_CAN;
    public static final Ikon TABLE = MaterialDesignT.TABLE;
    public static final Ikon TUNE = MaterialDesignT.TUNE;
    public static final Ikon NETWORK = MaterialDesignN.NETWORK;
    public static final Ikon LINK = MaterialDesignL.LINK;
    public static final Ikon MENU = MaterialDesignM.MENU;
    public static final Ikon WINDOWS = MaterialDesignW.WINDOW_MAXIMIZE;
    public static final Ikon MORE = MaterialDesignD.DOTS_HORIZONTAL;
    public static final Ikon CLOCK = MaterialDesignC.CLOCK;
    public static final Ikon LIGHT_THEME = MaterialDesignW.WEATHER_SUNNY;
    public static final Ikon DARK_THEME = MaterialDesignW.WEATHER_NIGHT;
    public static final Ikon THEME = MaterialDesignT.THEME_LIGHT_DARK;
    public static final Ikon TRAY = MaterialDesignT.TRAY_ARROW_DOWN;
    public static final Ikon HELP = MaterialDesignH.HELP_CIRCLE;
    public static final Ikon CLOUD_UPLOAD = MaterialDesignC.CLOUD_UPLOAD;
    public static final Ikon CLOUD_DOWNLOAD = MaterialDesignC.CLOUD_DOWNLOAD;
    public static final Ikon FOLDER_PLUS = MaterialDesignF.FOLDER_PLUS;
    public static final Ikon FILE_PLUS = MaterialDesignF.FILE_PLUS;
    public static final Ikon FOLDER_MOVE = MaterialDesignF.FOLDER_MOVE;
    public static final Ikon SORT = MaterialDesignS.SORT;
    public static final Ikon FILE_SETTINGS = MaterialDesignF.FILE_SETTINGS;
    public static final Ikon IMAGE = FILE_IMAGE;
    public static final Ikon CODE = MaterialDesignC.CODE_TAGS;
    public static final Ikon DOCUMENT = FILE_DOCUMENT_ICON;
    public static final Ikon SELECT_ALL = MaterialDesignS.SELECT_ALL;
    public static final Ikon CUT = MaterialDesignC.CONTENT_CUT;
    public static final Ikon ARROW_UP = MaterialDesignA.ARROW_UP;
}
