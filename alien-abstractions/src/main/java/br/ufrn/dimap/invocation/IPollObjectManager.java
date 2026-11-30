package br.ufrn.dimap.invocation;

import br.ufrn.dimap.invocation.types.IStoredObject;

import java.time.Duration;
import java.util.List;

public interface IPollObjectManager<TObjectId> {
    TObjectId register();
    TObjectId register(Object object);
    void registerObject(TObjectId objectId, Object object);

    TObjectId unregister(TObjectId objectId);
    void unregisterExpired(Duration maxAge);
    boolean isAvailable(TObjectId objectId);
    IStoredObject.Instance get(TObjectId objectId);
}
