package br.ufrn.dimap.invocation.types;

import java.time.Instant;
import java.util.UUID;

public class StoredObject implements IStoredObject<UUID> {
    private final UUID uuid;
    private boolean isAvailable;
    private Object object;
    private Instant updatedAt;

    public record Instance(
        UUID uuid,
        Object object,
        String updatedAt
    ) implements IStoredObject.Instance {
    }

    public StoredObject(UUID uuid) {
        this.uuid = uuid;
        this.isAvailable = false;
        this.object = null;
        this.updatedAt = Instant.now();
    }

    public StoredObject(UUID uuid, Object object) {
        this.uuid = uuid;
        this.isAvailable = true;
        this.object = object;
        this.updatedAt = Instant.now();
    }

    @Override
    public synchronized void register(Object object) {
        if (this.isAvailable) {
            throw new IllegalArgumentException("Object is already available");
        }

        this.isAvailable = true;
        this.object = object;
        this.updatedAt = Instant.now();
    }

    @Override
    public synchronized boolean isAvailable() {
        return this.isAvailable;
    }

    @Override
    public UUID getId() {
        return this.uuid;
    }

    @Override
    public synchronized Instant getUpdatedAt() {
        return this.updatedAt;
    }

    @Override
    public synchronized Object getObject() {
        return this.object;
    }

    @Override
    public synchronized Instance get() {
        if (!this.isAvailable) {
            throw new IllegalArgumentException("Object is not available");
        }

        return new Instance(this.uuid, this.object, this.updatedAt.toString());
    }
}
