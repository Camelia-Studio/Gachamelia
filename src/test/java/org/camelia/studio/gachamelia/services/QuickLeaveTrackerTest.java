package org.camelia.studio.gachamelia.services;

import org.camelia.studio.gachamelia.api.dto.ApiDiscordServer;
import org.camelia.studio.gachamelia.api.dto.ApiServerSettings;
import org.camelia.studio.gachamelia.api.dto.CatalogueEnvelope;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuickLeaveTrackerTest {
    private final ManualScheduledExecutor scheduler = new ManualScheduledExecutor();
    private final QuickLeaveTracker tracker = new QuickLeaveTracker(scheduler);
    private final List<String> sent = new ArrayList<>();

    @Test
    void welcomeIsSentOnlyOnceTheDelayHasElapsed() {
        QuickLeaveTracker.Arrival arrival = tracker.recordArrival("guild-1", "user-1", Duration.ofMinutes(10));
        arrival.deliverWelcome(() -> sent.add("welcome"));

        assertThat(sent).isEmpty();
        assertThat(scheduler.scheduledDelaysMillis()).containsExactly(Duration.ofMinutes(10).toMillis());

        scheduler.runDueTasks();

        assertThat(sent).containsExactly("welcome");
        assertThat(tracker.recordDeparture("guild-1", "user-1")).isFalse();
    }

    @Test
    void departureBeforeTheDelayCancelsTheWelcomeAndIsReportedAsQuick() {
        QuickLeaveTracker.Arrival arrival = tracker.recordArrival("guild-1", "user-1", Duration.ofMinutes(10));
        arrival.deliverWelcome(() -> sent.add("welcome"));

        assertThat(tracker.recordDeparture("guild-1", "user-1")).isTrue();
        scheduler.runDueTasks();

        assertThat(sent).isEmpty();
        assertThat(tracker.recordDeparture("guild-1", "user-1")).isFalse();
    }

    @Test
    void departureBeforeTheWelcomeIsReadyStillDropsIt() {
        QuickLeaveTracker.Arrival arrival = tracker.recordArrival("guild-1", "user-1", Duration.ofMinutes(10));

        assertThat(tracker.recordDeparture("guild-1", "user-1")).isTrue();
        arrival.deliverWelcome(() -> sent.add("welcome"));
        scheduler.runDueTasks();

        assertThat(sent).isEmpty();
    }

    @Test
    void welcomeReadyAfterTheDelayIsSentImmediately() {
        QuickLeaveTracker.Arrival arrival = tracker.recordArrival("guild-1", "user-1", Duration.ofMinutes(10));
        scheduler.runDueTasks();

        arrival.deliverWelcome(() -> sent.add("welcome"));

        assertThat(sent).containsExactly("welcome");
    }

    @Test
    void arrivalsAreTrackedPerGuildAndMember() {
        tracker.recordArrival("guild-1", "user-1", Duration.ofMinutes(10));

        assertThat(tracker.recordDeparture("guild-2", "user-1")).isFalse();
        assertThat(tracker.recordDeparture("guild-1", "user-2")).isFalse();
        assertThat(tracker.recordDeparture("guild-1", "user-1")).isTrue();
    }

    @Test
    void delayIsReadFromServerSettingsOnlyWhenEnabled() {
        assertThat(QuickLeaveTracker.delayFor(catalogue(new ApiServerSettings("1", "2", "3", true, 7))))
                .contains(Duration.ofMinutes(7));
        assertThat(QuickLeaveTracker.delayFor(catalogue(new ApiServerSettings("1", "2", "3", false, 7)))).isEmpty();
        assertThat(QuickLeaveTracker.delayFor(catalogue(new ApiServerSettings("1", "2", "3")))).isEmpty();
        assertThat(QuickLeaveTracker.delayFor(catalogue(null))).isEmpty();
    }

    private static CatalogueEnvelope catalogue(ApiServerSettings settings) {
        return new CatalogueEnvelope(new ApiDiscordServer("guild-1", "Guild", null, settings), null, null);
    }
}
