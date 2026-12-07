package africa.jopen.wayfar.ui;

import org.kordamp.ikonli.Ikon;
import javafx.scene.paint.Color;

import java.util.Locale;
import java.util.Set;

/** Shared, bundled vector icons for local and remote file listings. */
public final class FileTypeIcons {
    private static final Color FOLDER_COLOR = Color.web("#d99a28");
    private static final Color IMAGE_COLOR = Color.web("#c05ad8");
    private static final Color AUDIO_COLOR = Color.web("#df4f91");
    private static final Color VIDEO_COLOR = Color.web("#e45b55");
    private static final Color ARCHIVE_COLOR = Color.web("#bd7b36");
    private static final Color PACKAGE_COLOR = Color.web("#8d69d5");
    private static final Color DATABASE_COLOR = Color.web("#3186c7");
    private static final Color CONFIG_COLOR = Color.web("#7c8797");
    private static final Color CODE_COLOR = Color.web("#278f82");
    private static final Color DOCUMENT_COLOR = Color.web("#4280d1");
    private static final Color LINK_COLOR = Color.web("#17a6a0");
    private static final Color FILE_COLOR = Color.web("#6f7f91");
    private static final Set<String> IMAGE = Set.of("png", "jpg", "jpeg", "gif", "svg", "webp", "bmp", "heic", "tif", "tiff", "ico", "avif");
    private static final Set<String> AUDIO = Set.of("mp3", "wav", "flac", "aac", "ogg", "m4a", "wma", "opus");
    private static final Set<String> VIDEO = Set.of("mp4", "m4v", "mov", "mkv", "avi", "webm", "mpeg", "mpg", "wmv");
    private static final Set<String> ARCHIVE = Set.of("zip", "7z", "rar", "tar", "gz", "bz2", "xz", "zst", "tgz", "dmg", "iso");
    private static final Set<String> PACKAGE = Set.of("jar", "war", "ear", "apk", "aab", "deb", "rpm", "msi", "exe", "appimage", "whl");
    private static final Set<String> DATABASE = Set.of("db", "sqlite", "sqlite3", "sql", "mdb", "accdb");
    private static final Set<String> CONFIG = Set.of("ini", "conf", "cfg", "properties", "toml", "yaml", "yml", "env", "lock", "editorconfig");
    private static final Set<String> CODE = Set.of("java", "kt", "kts", "scala", "groovy", "js", "jsx", "ts", "tsx", "py", "pyw", "c", "h", "cpp", "hpp", "cs", "go", "rs", "sh", "bash", "zsh", "fish", "php", "rb", "swift", "dart", "lua", "r", "pl", "xml", "json", "md", "txt", "html", "htm", "css", "scss", "less", "gradle", "makefile", "dockerfile");
    private static final Set<String> DOCUMENT = Set.of("pdf", "doc", "docx", "odt", "rtf", "xls", "xlsx", "ods", "ppt", "pptx", "odp", "csv", "tsv", "epub");

    private FileTypeIcons() { }

    public static Ikon forName(String name, boolean directory, boolean symlink) {
        if (directory) return Icons.FOLDER;
        if (symlink) return Icons.LINK;
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String ext = dot < 0 ? lower : lower.substring(dot + 1);
        if (IMAGE.contains(ext)) return Icons.IMAGE;
        if (AUDIO.contains(ext)) return Icons.AUDIO;
        if (VIDEO.contains(ext)) return Icons.VIDEO;
        if (ARCHIVE.contains(ext)) return Icons.ARCHIVE;
        if (PACKAGE.contains(ext)) return Icons.PACKAGE;
        if (DATABASE.contains(ext)) return Icons.DATABASE;
        if (CONFIG.contains(ext)) return Icons.CONFIG;
        if (CODE.contains(ext) || lower.equals("makefile") || lower.equals("dockerfile")) return Icons.CODE;
        if (DOCUMENT.contains(ext)) return Icons.DOCUMENT;
        return Icons.FILE;
    }

    public static Color colorForName(String name, boolean directory, boolean symlink) {
        if (directory) return FOLDER_COLOR;
        if (symlink) return LINK_COLOR;
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String ext = dot < 0 ? lower : lower.substring(dot + 1);
        if (IMAGE.contains(ext)) return IMAGE_COLOR;
        if (AUDIO.contains(ext)) return AUDIO_COLOR;
        if (VIDEO.contains(ext)) return VIDEO_COLOR;
        if (ARCHIVE.contains(ext)) return ARCHIVE_COLOR;
        if (PACKAGE.contains(ext)) return PACKAGE_COLOR;
        if (DATABASE.contains(ext)) return DATABASE_COLOR;
        if (CONFIG.contains(ext)) return CONFIG_COLOR;
        if (CODE.contains(ext) || lower.equals("makefile") || lower.equals("dockerfile")) return CODE_COLOR;
        if (DOCUMENT.contains(ext)) return DOCUMENT_COLOR;
        return FILE_COLOR;
    }
}
