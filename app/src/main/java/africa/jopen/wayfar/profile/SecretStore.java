package africa.jopen.wayfar.profile;

/** Abstraction over OS keychain or the encrypted vault. */
public interface SecretStore {
    String get(String key) throws Exception;

    void put(String key, String value) throws Exception;

    void remove(String key) throws Exception;

    String name();
}
