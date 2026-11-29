package dev.acervocid.storage;

public interface ObjectStore {

    void put(String key, byte[] body, String contentType);

    byte[] get(String key);

    boolean exists(String key);
}
