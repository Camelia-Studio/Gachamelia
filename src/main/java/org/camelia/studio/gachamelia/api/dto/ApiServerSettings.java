package org.camelia.studio.gachamelia.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Duration;
import java.util.Optional;

public record ApiServerSettings(
        @JsonProperty("welcome_channel_id") String welcomeChannelId,
        @JsonProperty("bye_channel_id") String byeChannelId,
        @JsonProperty("staff_role_id") String staffRoleId,
        @JsonProperty("quick_leave_filter_enabled") Boolean quickLeaveFilterEnabled,
        @JsonProperty("quick_leave_delay_minutes") Integer quickLeaveDelayMinutes
) {
    public ApiServerSettings(String welcomeChannelId, String byeChannelId, String staffRoleId) {
        this(welcomeChannelId, byeChannelId, staffRoleId, null, null);
    }

    /**
     * Délai du filtre des départs rapides, vide quand le filtre est désactivé
     * (ou quand le backoffice ne le fournit pas).
     */
    public Optional<Duration> quickLeaveDelay() {
        if (!Boolean.TRUE.equals(quickLeaveFilterEnabled) || quickLeaveDelayMinutes == null || quickLeaveDelayMinutes <= 0) {
            return Optional.empty();
        }
        return Optional.of(Duration.ofMinutes(quickLeaveDelayMinutes));
    }
}
