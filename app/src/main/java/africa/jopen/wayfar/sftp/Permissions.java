package africa.jopen.wayfar.sftp;

/** POSIX permission conversion and bit helpers. */
public final class Permissions {
    private Permissions() {
    }

    public static final int SETUID = 04000;
    public static final int SETGID = 02000;
    public static final int STICKY = 01000;
    public static final int DIRECTORY = 0040000;
    public static final int SYMLINK = 0120000;
    public static final int REGULAR = 0100000;

    public static String symbolic(int mode) {
        StringBuilder sb = new StringBuilder(10);
        if ((mode & DIRECTORY) == DIRECTORY) {
            sb.append('d');
        } else if ((mode & SYMLINK) == SYMLINK) {
            sb.append('l');
        } else {
            sb.append('-');
        }
        sb.append(read(mode, 0400)).append(write(mode, 0200)).append(exec(mode, 0100, mode & SETUID, 's', 'S'));
        sb.append(read(mode, 040)).append(write(mode, 020)).append(exec(mode, 010, mode & SETGID, 's', 'S'));
        sb.append(read(mode, 04)).append(write(mode, 02)).append(exec(mode, 01, mode & STICKY, 't', 'T'));
        return sb.toString();
    }

    private static char read(int mode, int bit) {
        return (mode & bit) != 0 ? 'r' : '-';
    }

    private static char write(int mode, int bit) {
        return (mode & bit) != 0 ? 'w' : '-';
    }

    private static char exec(int mode, int bit, int special, char specialSet, char specialUnset) {
        boolean x = (mode & bit) != 0;
        boolean s = special != 0;
        if (s) {
            return x ? specialSet : specialUnset;
        }
        return x ? 'x' : '-';
    }

    /** Four-digit octal (special bits included) without the file type. */
    public static String octal(int mode) {
        int value = mode & 07777;
        return String.format("%04o", value);
    }

    public static int parseOctal(String text) {
        String cleaned = text == null ? "" : text.trim().replaceAll("[^0-7]", "");
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Enter an octal mode such as 644 or 755");
        }
        if (cleaned.length() > 4) {
            throw new IllegalArgumentException("Use at most four octal digits");
        }
        return Integer.parseInt(cleaned, 8);
    }

    public static int withBit(int mode, int bit, boolean set) {
        return set ? (mode | bit) : (mode & ~bit);
    }

    public static boolean hasBit(int mode, int bit) {
        return (mode & bit) != 0;
    }

    /** Remove the file-type bits to get the mode used by SFTP/chmod. */
    public static int permissionBits(int mode) {
        return mode & 07777;
    }

    public static boolean isDirectory(int mode) {
        return (mode & DIRECTORY) == DIRECTORY;
    }

    public static boolean isSymlink(int mode) {
        return (mode & SYMLINK) == SYMLINK;
    }

    public static boolean isDangerous(int mode) {
        return (mode & 0002) != 0;
    }
}
