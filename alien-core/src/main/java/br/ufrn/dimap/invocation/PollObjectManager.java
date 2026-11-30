package br.ufrn.dimap.invocation;

import br.ufrn.dimap.invocation.types.IStoredObject;
import br.ufrn.dimap.invocation.types.StoredObject;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PollObjectManager implements IPollObjectManager<UUID> {
    private final Map<UUID, IStoredObject<UUID>> objects = new ConcurrentHashMap<>();

    @Override
    public UUID register() {
        UUID uuid = UUID.randomUUID();
        objects.put(uuid, new StoredObject(uuid));
        return uuid;
    }

    @Override
    public UUID register(Object object) {
        UUID uuid = UUID.randomUUID();
        objects.put(uuid, new StoredObject(uuid, object));
        return uuid;
    }

    @Override
    public void registerObject(UUID objectId, Object object) {
        if (objectId == null) {
            throw new IllegalArgumentException("Object id cannot be null");
        }

        IStoredObject<UUID> updated = objects.computeIfPresent(objectId, (id, stored) -> {
            stored.register(object);
            return stored;
        });

        if (updated == null) {
            throw new NoSuchElementException("No stored object found for id: " + objectId);
        }
    }

    @Override
    public UUID unregister(UUID objectId) {
        if (objectId == null) {
            throw new IllegalArgumentException("Object id cannot be null");
        }

        IStoredObject<UUID> removed = objects.remove(objectId);
        if (removed == null) {
            throw new NoSuchElementException("No stored object found for id: " + objectId);
        }

        return objectId;
    }

    @Override
    public void unregisterExpired(Duration maxAge) {
        if (maxAge == null) {
            throw new IllegalArgumentException("maxAge must not be null");
        }

        Instant now = Instant.now();
        objects.entrySet().removeIf(entry ->
                Duration.between(entry.getValue().getUpdatedAt(), now).compareTo(maxAge) > 0
        );
    }

    @Override
    public boolean isAvailable(UUID objectId) {
        if (objectId == null) {
            return false;
        }

        IStoredObject<UUID> stored = objects.get(objectId);
        return stored != null && stored.isAvailable();
    }

    @Override
    public IStoredObject.Instance get(UUID objectId) {
        if (objectId == null) {
            throw new IllegalArgumentException("Object id cannot be null");
        }

        IStoredObject<UUID> stored = objects.get(objectId);
        if (stored == null) {
            throw new NoSuchElementException("No stored object found for id: " + objectId);
        }

        return stored.get();
    }
}
