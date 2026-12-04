package africa.jopen.wayfar.profile;

import africa.jopen.wayfar.AppPaths;
import africa.jopen.wayfar.Json;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/** Encrypted .wayfar profile document. The wrapping key lives only in OS keychain/encrypted vault. */
public final class SecureProfileFile {
    private static final String KEY_NAME = "wayfar:profile-file-key:v1";
    private static final byte[] AAD = "Wayfar secure profile v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();

    public static final class Envelope {
        public int version = 1;
        public String iv;
        public String ciphertext;
    }

    public static final class Contents {
        public Profile profile;
        public String password = "";
        public String keyPassphrase = "";
        public String proxyPassword = "";
    }

    private SecureProfileFile() {}

    public static Path save(Path profilesDir, Profile profile, String password,
                            String keyPassphrase, String proxyPassword, SecretService secrets) throws Exception {
        byte[] key = getKey(secrets, true);
        try {
            Contents contents = new Contents();
            contents.profile = profile;
            contents.password = nonNull(password);
            contents.keyPassphrase = nonNull(keyPassphrase);
            contents.proxyPassword = nonNull(proxyPassword);
            byte[] clear = Json.mapper().writeValueAsBytes(contents);
            byte[] iv = new byte[12];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            cipher.updateAAD(AAD);
            Envelope envelope = new Envelope();
            envelope.iv = Base64.getEncoder().encodeToString(iv);
            envelope.ciphertext = Base64.getEncoder().encodeToString(cipher.doFinal(clear));
            Arrays.fill(clear, (byte) 0);
            String safe = safeName(profile.name);
            String id = profile.id == null ? "profile" : profile.id.replaceAll("[^a-zA-Z0-9]", "");
            String suffix = id.length() > 8 ? id.substring(0, 8) : id;
            Path file = profilesDir.resolve(safe + "-" + suffix + ".wayfar");
            Json.write(file, envelope);
            return file;
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public static Contents load(Path file, SecretService secrets) throws Exception {
        Envelope envelope = Json.mapper().readValue(file.toFile(), Envelope.class);
        if (envelope.version != 1 || envelope.iv == null || envelope.ciphertext == null)
            throw new IOException("Unsupported or incomplete Wayfar profile file");
        byte[] key = getKey(secrets, false);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, Base64.getDecoder().decode(envelope.iv)));
            cipher.updateAAD(AAD);
            byte[] clear = cipher.doFinal(Base64.getDecoder().decode(envelope.ciphertext));
            try {
                Contents contents = Json.mapper().readValue(clear, Contents.class);
                if (contents.profile == null) throw new IOException("Profile data is missing");
                return contents;
            } finally {
                Arrays.fill(clear, (byte) 0);
            }
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private static byte[] getKey(SecretService secrets, boolean create) {
        String encoded = secrets.getSecret(KEY_NAME);
        if (encoded == null || encoded.isBlank()) {
            if (!create) throw new IllegalStateException("This .wayfar file was not encrypted by this Wayfar installation or its credential store is unavailable.");
            byte[] generated = new byte[32];
            RANDOM.nextBytes(generated);
            encoded = Base64.getEncoder().encodeToString(generated);
            secrets.setSecret(KEY_NAME, encoded);
            Arrays.fill(generated, (byte) 0);
        }
        byte[] key = Base64.getDecoder().decode(encoded);
        if (key.length != 32) throw new IllegalStateException("The Wayfar profile encryption key is invalid.");
        return key;
    }

    private static String safeName(String value) {
        String name = value == null ? "Profile" : value.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("\\.+$", "");
        if (name.isBlank()) name = "Profile";
        return name.length() > 100 ? name.substring(0, 100) : name;
    }

    private static String nonNull(String value) { return value == null ? "" : value; }
}
