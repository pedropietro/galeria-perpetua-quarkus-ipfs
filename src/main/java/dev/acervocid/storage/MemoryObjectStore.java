package dev.acervocid.storage;

import java.util.concurrent.ConcurrentHashMap;

import dev.acervocid.ApiException;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
@IfBuildProfile("test")
public class MemoryObjectStore implements ObjectStore {

    private final ConcurrentHashMap<String, Blob> objects = new ConcurrentHashMap<>();

    @Override
    public void put(String key, byte[] body, String contentType) {
        objects.put(key, new Blob(body.clone(), contentType));
    }

    @Override
    public byte[] get(String key) {
        Blob blob = objects.get(key);
        if (blob == null) {
            throw new ApiException(404, "Objeto ausente no armazenamento de teste: " + key);
        }
        return blob.body.clone();
    }

    @Override
    public boolean exists(String key) {
        return objects.containsKey(key);
    }

    private record Blob(byte[] body, String contentType) {
    }
}
