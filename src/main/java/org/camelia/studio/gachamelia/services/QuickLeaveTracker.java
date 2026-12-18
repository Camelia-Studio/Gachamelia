package org.camelia.studio.gachamelia.services;

import org.camelia.studio.gachamelia.api.dto.CatalogueEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Filtre des départs rapides : retient les arrivées récentes en mémoire pour différer
 * l'annonce d'arrivée et taire l'arrivée comme le départ d'un membre parti trop vite
 * (typiquement banni par un bot de modération peu après son arrivée).
 */
public class QuickLeaveTracker implements AutoCloseable {
    private static final Logger logger = LoggerFactory.getLogger(QuickLeaveTracker.class);

    private final ScheduledExecutorService executor;
    private final Map<String, Arrival> arrivals = new ConcurrentHashMap<>();

    public QuickLeaveTracker() {
        this(Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "quick-leave-tracker");
            thread.setDaemon(true);
            return thread;
        }));
    }

    public QuickLeaveTracker(ScheduledExecutorService executor) {
        this.executor = Objects.requireNonNull(executor);
    }

    /**
     * Enregistre une arrivée. L'annonce confiée ensuite à {@link Arrival#deliverWelcome(Runnable)}
     * ne part qu'à la fin du délai, et seulement si le membre n'est pas reparti entre-temps.
     */
    public Arrival recordArrival(String guildId, String userId, Duration delay) {
        String key = key(guildId, userId);
        Arrival arrival = new Arrival(key);
        Arrival previous = arrivals.put(key, arrival);
        if (previous != null) {
            previous.cancel();
        }
        try {
            arrival.schedule(executor.schedule(() -> arrival.expire(), delay.toMillis(), TimeUnit.MILLISECONDS));
        } catch (RejectedExecutionException exception) {
            arrivals.remove(key, arrival);
            arrival.expire();
        }
        return arrival;
    }

    /**
     * Enregistre un départ.
     *
     * @return {@code true} si le membre part avant la fin du délai : ni l'arrivée ni le départ ne
     * doivent alors être annoncés.
     */
    public boolean recordDeparture(String guildId, String userId) {
        Arrival arrival = arrivals.remove(key(guildId, userId));
        return arrival != null && arrival.cancel();
    }

    @Override
    public void close() {
        executor.shutdownNow();
        arrivals.clear();
    }

    /** Délai du filtre pour ce serveur, vide si le filtre est désactivé. */
    public static Optional<Duration> delayFor(CatalogueEnvelope catalogue) {
        if (catalogue == null || catalogue.server() == null || catalogue.server().settings() == null) {
            return Optional.empty();
        }
        return catalogue.server().settings().quickLeaveDelay();
    }

    private static String key(String guildId, String userId) {
        return guildId + ":" + userId;
    }

    public final class Arrival {
        private final String key;
        private ScheduledFuture<?> expiry;
        private Runnable welcome;
        private boolean expired;
        private boolean cancelled;

        private Arrival(String key) {
            this.key = key;
        }

        /**
         * Confie l'annonce d'arrivée : envoyée à la fin du délai (tout de suite s'il est déjà écoulé),
         * abandonnée si le membre est reparti.
         */
        public void deliverWelcome(Runnable welcome) {
            boolean sendNow;
            synchronized (this) {
                if (cancelled) {
                    return;
                }
                sendNow = expired;
                if (!sendNow) {
                    this.welcome = welcome;
                }
            }
            if (sendNow) {
                runWelcome(welcome);
            }
        }

        private synchronized void schedule(ScheduledFuture<?> expiry) {
            this.expiry = expiry;
            if (cancelled) {
                expiry.cancel(false);
            }
        }

        private void expire() {
            Runnable pendingWelcome;
            synchronized (this) {
                if (cancelled || expired) {
                    return;
                }
                expired = true;
                pendingWelcome = welcome;
                welcome = null;
            }
            arrivals.remove(key, this);
            if (pendingWelcome != null) {
                runWelcome(pendingWelcome);
            }
        }

        private synchronized boolean cancel() {
            if (expired || cancelled) {
                return false;
            }
            cancelled = true;
            welcome = null;
            if (expiry != null) {
                expiry.cancel(false);
            }
            return true;
        }

        private void runWelcome(Runnable welcome) {
            try {
                welcome.run();
            } catch (RuntimeException exception) {
                logger.warn("Impossible d'envoyer l'annonce d'arrivée différée ({})", key, exception);
            }
        }
    }
}
