package africa.jopen.wayfar.profile;

import africa.jopen.wayfar.Json;
import com.fasterxml.jackson.annotation.JsonIgnore;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Portable encrypted secret store. AES-256-GCM with a PBKDF2-HMAC-SHA256 key.
 * The plaintext is a JSON map keyed by profile id.
 */
public final class EncryptedVault {
    public static final int FORMAT_VERSION = 1;
    private static final int ITERATIONS = 310_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int KEY_BITS = 256;
    private static final int GCM_TAG_BITS = 128;

    /** On-disk envelope. */
    public static final class Envelope {
        public int version = FORMAT_VERSION;
        public String salt = "";
        public int iterations = ITERATIONS;
        public String iv = "";
        public String ciphertext = "";
    }

    private final Path file;
    private final SecureRandom random = new SecureRandom();
    private byte[] key;
    private Map<String, String> secrets = new LinkedHashMap<>();

    public EncryptedVault(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    public boolean exists() {
        return Files.exists(file);
    }

    public synchronized boolean isUnlocked() {
        return key != null;
    }

    public synchronized boolean isInitialized() {
        return Files.exists(file);
    }

    /** Create a new vault, replacing any existing one. */
    public synchronized void create(char[] masterPassword) throws Exception {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        this.key = deriveKey(masterPassword, salt, ITERATIONS);
        this.secrets = new LinkedHashMap<>();
        save(salt, ITERATIONS);
    }

    /** Unlock an existing vault. Throws IllegalArgumentException on a wrong password. */
    public synchronized void unlock(char[] masterPassword) throws Exception {
        Envelope envelope = Json.read(file, Envelope.class, null);
        if (envelope == null || envelope.salt == null || envelope.salt.isBlank()) {
            throw new IOException("Vault file is missing or corrupt");
        }
        byte[] salt = Base64.getDecoder().decode(envelope.salt);
        byte[] derived = deriveKey(masterPassword, salt, envelope.iterations);
        byte[] iv = Base64.getDecoder().decode(envelope.iv);
        byte[] cipherText = Base64.getDecoder().decode(envelope.ciphertext);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(derived, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(cipherText);
            @SuppressWarnings("unchecked")
            Map<String, String> loaded = Json.mapper().readValue(plain, LinkedHashMap.class);
            this.secrets = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : loaded.entrySet()) {
                this.secrets.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
            this.key = derived;
        } catch (javax.crypto.AEADBadTagException e) {
            Arrays.fill(derived, (byte) 0);
            throw new IllegalArgumentException("Wrong master password");
        }
    }

    public synchronized String get(String name) {
        requireUnlocked();
        return secrets.get(name);
    }

    public synchronized void put(String name, String value) throws Exception {
        requireUnlocked();
        if (value == null) {
            secrets.remove(name);
        } else {
            secrets.put(name, value);
        }
        saveCurrent();
    }

    public synchronized void remove(String name) throws Exception {
        put(name, null);
    }

    public synchronized void lock() {
        if (key != null) {
            Arrays.fill(key, (byte) 0);
        }
        key = null;
        secrets.clear();
    }

    @JsonIgnore
    public synchronized int size() {
        return secrets.size();
    }

    private void saveCurrent() throws Exception {
        Envelope old = Json.read(file, Envelope.class, null);
        if (old == null) {
            throw new IOException("Vault is not initialized");
        }
        save(Base64.getDecoder().decode(old.salt), old.iterations);
    }

    private synchronized void save(byte[] salt, int iterations) throws Exception {
        requireUnlocked();
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        byte[] plain = Json.mapper().writeValueAsBytes(secrets);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] cipherText = cipher.doFinal(plain);
        Envelope envelope = new Envelope();
        envelope.salt = Base64.getEncoder().encodeToString(salt);
        envelope.iterations = iterations;
        envelope.iv = Base64.getEncoder().encodeToString(iv);
        envelope.ciphertext = Base64.getEncoder().encodeToString(cipherText);
        Json.write(file, envelope);
        Arrays.fill(plain, (byte) 0);
    }

    private void requireUnlocked() {
        if (key == null) {
            throw new IllegalStateException("Vault is locked");
        }
    }

    private static byte[] deriveKey(char[] password, byte[] salt, int iterations) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return factory.generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    /** Test helper. */
    public static String fingerprint(byte[] salt, int iterations) {
        return iterations + ":" + Base64.getEncoder().encodeToString(salt);
    }

    /** Test helper. */
    public static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
