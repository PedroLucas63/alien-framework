package br.ufrn.dimap.invocation;

import br.ufrn.dimap.annotations.binding.Param;
import br.ufrn.dimap.annotations.routing.Controller;
import br.ufrn.dimap.annotations.routing.MapGet;
import br.ufrn.dimap.invocation.types.IStoredObject;

import java.util.UUID;

@Controller("__poll")
public class PollObjectController {
    private final IPollObjectManager<UUID> pollObjectManager;

    public PollObjectController(IPollObjectManager<UUID> pollObjectManager) {
        this.pollObjectManager = pollObjectManager;
    }

    @MapGet("/{id}")
    public IStoredObject.Instance get(@Param("id") UUID id) {
        return pollObjectManager.get(id);
    }

    @MapGet("/{id}/available")
    public boolean available(@Param("id") UUID id) {
        return pollObjectManager.isAvailable(id);
    }
}
