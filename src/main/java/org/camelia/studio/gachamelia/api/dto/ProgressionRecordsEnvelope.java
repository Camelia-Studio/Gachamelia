package org.camelia.studio.gachamelia.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/** Tableau des hauts-faits d'un serveur : top 5 par catégorie, dans l'ordre du classement. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProgressionRecordsEnvelope(Map<String, List<Entry>> records, Stats stats,
                                         @JsonProperty("public_channel_role_id") String publicChannelRoleId) {
    public ProgressionRecordsEnvelope {
        records = records == null ? Map.of() : records;
    }

    public List<Entry> category(String key) {
        List<Entry> entries = records.get(key);
        return entries == null ? List.of() : entries;
    }

    /** Statistiques du serveur ; null avec un backoffice antérieur. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Stats(
            @JsonProperty("active_members") Periods activeMembers,
            @JsonProperty("member_daily_xp") Periods memberDailyXp,
            @JsonProperty("server_daily_xp") Periods serverDailyXp,
            List<Channel> channels
    ) {
        public Stats {
            channels = channels == null ? List.of() : channels;
        }
    }

    /** Valeur sur les 30 derniers jours et depuis le début. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Periods(long recent, @JsonProperty("all_time") long allTime) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Channel(@JsonProperty("channel_id") String channelId, long xp) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(
            int position,
            long value,
            @JsonProperty("user_discord_id") String userDiscordId,
            @JsonProperty("player_name") String playerName,
            @JsonProperty("achieved_at") String achievedAt
    ) {
    }
}
