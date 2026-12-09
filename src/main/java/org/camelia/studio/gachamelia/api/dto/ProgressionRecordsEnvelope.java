package org.camelia.studio.gachamelia.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/** Tableau des hauts-faits d'un serveur : top 5 par catégorie, dans l'ordre du classement. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProgressionRecordsEnvelope(Map<String, List<Entry>> records) {
    public ProgressionRecordsEnvelope {
        records = records == null ? Map.of() : records;
    }

    public List<Entry> category(String key) {
        List<Entry> entries = records.get(key);
        return entries == null ? List.of() : entries;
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
