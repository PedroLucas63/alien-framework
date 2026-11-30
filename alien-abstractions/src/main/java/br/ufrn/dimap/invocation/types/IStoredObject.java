package br.ufrn.dimap.invocation.types;

import java.time.Instant;

public interface IStoredObject<TObjectId> {
    interface Instance {
    }

    void register(Object object);
    boolean isAvailable();
    TObjectId getId();
    Instant getUpdatedAt();
    Object getObject();
    Instance get();
}
