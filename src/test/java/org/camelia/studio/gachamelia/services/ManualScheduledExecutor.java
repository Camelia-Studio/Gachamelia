package org.camelia.studio.gachamelia.services;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Planificateur de test : retient les tâches planifiées sans les exécuter ;
 * {@link #runDueTasks()} simule l'écoulement du délai.
 */
public final class ManualScheduledExecutor extends ScheduledThreadPoolExecutor {
    private final List<Scheduled> scheduled = new ArrayList<>();

    public ManualScheduledExecutor() {
        super(1, runnable -> {
            Thread thread = new Thread(runnable, "manual-scheduler");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
        ScheduledFuture<?> future = super.schedule(() -> { }, 1, TimeUnit.DAYS);
        scheduled.add(new Scheduled(command, future, unit.toMillis(delay)));
        return future;
    }

    public List<Long> scheduledDelaysMillis() {
        return scheduled.stream().map(Scheduled::delayMillis).toList();
    }

    /** Exécute toutes les tâches non annulées, comme si leur délai était écoulé. */
    public void runDueTasks() {
        List<Scheduled> tasks = new ArrayList<>(scheduled);
        scheduled.clear();
        for (Scheduled task : tasks) {
            if (!task.future().isCancelled()) {
                task.command().run();
            }
        }
    }

    private record Scheduled(Runnable command, ScheduledFuture<?> future, long delayMillis) {
    }
}
