package africa.jopen.wayfar.profile;

import africa.jopen.wayfar.AppPaths;

import java.util.function.Supplier;

/** Chooses an OS keychain or the encrypted vault and handles master-password prompts lazily. */
public final class SecretService {
    public interface MasterPasswordProvider {
        char[] request(boolean creating);
    }

    private final AppPaths paths;
    private final boolean preferKeychain;
    private KeychainSecretStore keychain;
    private EncryptedVault vault;
    private MasterPasswordProvider prompt = creating -> null;
    private boolean keychainAllowed;

    public SecretService(AppPaths paths, boolean preferKeychain) {
        this.paths = paths;
        this.preferKeychain = preferKeychain;
        this.keychainAllowed = preferKeychain && KeychainSecretStore.isSupported();
        if (keychainAllowed) {
            this.keychain = new KeychainSecretStore();
        }
        this.vault = new EncryptedVault(paths.vaultFile());
    }

    public static SecretService create(java.nio.file.Path vaultFile) {
        return new SecretService(AppPaths.defaultPaths(), true);
    }

    public void setMasterPasswordProvider(MasterPasswordProvider provider) {
        this.prompt = provider == null ? creating -> null : provider;
    }

    public boolean usesKeychain() {
        return keychainAllowed;
    }

    public String storeName() {
        if (keychainAllowed) {
            return keychain.name();
        }
        return vault.exists() ? "Encrypted vault" : "Encrypted vault (new)";
    }

    public String passwordKey(Profile profile) {
        return "profile:" + profile.id + ":password";
    }

    public String keyPassphraseKey(Profile profile) {
        return "profile:" + profile.id + ":keypass";
    }

    public String proxyPasswordKey(Profile profile) {
        return "profile:" + profile.id + ":proxy";
    }

    public String getSecret(String key) {
        try {
            if (keychainAllowed) {
                String value = keychain.get(key);
                if (value != null) {
                    return value;
                }
            }
            if (!vault.exists()) {
                return null;
            }
            ensureUnlocked(false);
            return vault.get(key);
        } catch (Exception e) {
            throw new SecretServiceException("Could not read the saved credential. " + friendly(e), e);
        }
    }

    public void putSecret(String key, String value) {
        try {
            if (keychainAllowed) {
                keychain.put(key, value);
                return;
            }
            ensureUnlocked(!vault.exists());
            vault.put(key, value);
        } catch (Exception e) {
            throw new SecretServiceException("Could not save the credential. " + friendly(e), e);
        }
    }

    /** Alias for putSecret */
    public void setSecret(String key, String value) {
        putSecret(key, value);
    }

    public void removeSecret(String key) {
        try {
            if (keychainAllowed) {
                keychain.remove(key);
            }
            if (vault.exists()) {
                ensureUnlocked(false);
                vault.remove(key);
            }
        } catch (Exception e) {
            throw new SecretServiceException("Could not remove the saved credential. " + friendly(e), e);
        }
    }

    public void lock() {
        vault.lock();
    }

    private void ensureUnlocked(boolean create) {
        if (vault.isUnlocked()) {
            return;
        }
        for (int attempt = 0; attempt < 3; attempt++) {
            char[] password = prompt.request(create);
            if (password == null || password.length == 0) {
                throw new SecretServiceException("The master password is required to access saved passwords.", null);
            }
            try {
                if (create) {
                    vault.create(password);
                } else {
                    vault.unlock(password);
                }
                return;
            } catch (IllegalArgumentException wrong) {
                create = false;
                if (attempt == 2) {
                    throw new SecretServiceException("Wrong master password.", wrong);
                }
            } catch (Exception e) {
                throw new SecretServiceException("Could not unlock the encrypted vault. " + friendly(e), e);
            } finally {
                java.util.Arrays.fill(password, '\0');
            }
        }
    }

    private static String friendly(Exception e) {
        String m = e.getMessage();
        return m == null || m.isBlank() ? e.getClass().getSimpleName() : m;
    }

    public static final class SecretServiceException extends RuntimeException {
        public SecretServiceException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
