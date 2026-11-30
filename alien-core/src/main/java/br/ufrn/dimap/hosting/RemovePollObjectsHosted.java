package br.ufrn.dimap.hosting;

import br.ufrn.dimap.invocation.IPollObjectManager;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class RemovePollObjectsHosted implements IHostedService {

    private static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(30);
    private static final Duration DEFAULT_TIME_DIFFERENCE_LIMIT = Duration.ofMinutes(30);

    private final IPollObjectManager<UUID> pollObjectManager;
    private final Duration timeDifferenceLimit;
    private final Duration interval;
    private ScheduledExecutorService scheduler;

    public RemovePollObjectsHosted(IPollObjectManager<UUID> pollObjectManager) {
        this(pollObjectManager, DEFAULT_TIME_DIFFERENCE_LIMIT, DEFAULT_INTERVAL);
    }

    public RemovePollObjectsHosted(
            IPollObjectManager<UUID> pollObjectManager, Duration timeDifferenceLimit, Duration interval
    ) {
        this.pollObjectManager = Objects.requireNonNull(pollObjectManager, "pollObjectManager must not be null");
        this.timeDifferenceLimit = Objects.requireNonNull(timeDifferenceLimit, "timeDifferenceLimit must not be null");
        this.interval = Objects.requireNonNull(interval, "interval must not be null");
    }

    @Override
    public synchronized void start() {
        if (scheduler != null && !scheduler.isShutdown()) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(
                Thread.ofVirtual().name("remove-poll-objects-hosted-", 0).factory()
        );
        long delayMillis = Math.max(1L, interval.toMillis());
        scheduler.scheduleAtFixedRate(
                this::runRemoveSafely,
                delayMillis,
                delayMillis,
                TimeUnit.MILLISECONDS
        );
    }

    @Override
    public synchronized void stop() {
        if (scheduler == null) {
            return;
        }
        scheduler.shutdownNow();
        try {
            scheduler.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            scheduler = null;
        }
    }

    private void runRemoveSafely() {
        try {
            pollObjectManager.unregisterExpired(timeDifferenceLimit);
        } catch (RuntimeException ignored) {
            // Keep periodic remove alive if a single pass encounters an error.
        }
    }
}
