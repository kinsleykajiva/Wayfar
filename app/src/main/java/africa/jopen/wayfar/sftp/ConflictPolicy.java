package africa.jopen.wayfar.sftp;

import africa.jopen.wayfar.profile.OverwritePolicy;

import java.time.Instant;

/** Pure overwrite decision logic, testable without UI. */
public final class ConflictPolicy {
    private ConflictPolicy() {
    }

    public enum Action {
        PROCEED, SKIP, ASK
    }

    public record Decision(Action action, long offset, boolean rename, String renameTo) {
        public static Decision proceed(long offset) {
            return new Decision(Action.PROCEED, offset, false, null);
        }

        public static Decision skip() {
            return new Decision(Action.SKIP, 0, false, null);
        }

        public static Decision ask() {
            return new Decision(Action.ASK, 0, false, null);
        }

        public static Decision rename(String name) {
            return new Decision(Action.PROCEED, 0, true, name);
        }
    }

    public static Decision decide(OverwritePolicy policy, boolean targetExists,
                                  long sourceSize, Instant sourceModified,
                                  long targetSize, Instant targetModified) {
        if (!targetExists) {
            return Decision.proceed(0);
        }
        if (policy == null) {
            policy = OverwritePolicy.ASK;
        }
        return switch (policy) {
            case ASK -> Decision.ask();
            case OVERWRITE -> Decision.proceed(0);
            case SKIP -> Decision.skip();
            case RENAME -> Decision.rename(null);
            case RESUME -> Decision.proceed(targetSize < sourceSize ? targetSize : 0);
            case OVERWRITE_IF_NEWER -> {
                if (targetModified == null || sourceModified == null || sourceModified.isAfter(targetModified)) {
                    yield Decision.proceed(0);
                }
                yield Decision.skip();
            }
        };
    }

    public static String renameCandidate(String name, int attempt) {
        String base = name == null || name.isBlank() ? "file" : name;
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        String ext = dot > 0 ? base.substring(dot) : "";
        String suffix = attempt <= 0 ? " (copy)" : " (copy " + attempt + ")";
        return stem + suffix + ext;
    }
}
