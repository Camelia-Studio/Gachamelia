package org.camelia.studio.gachamelia.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record XpAwardRequest(
        String source,
        @JsonProperty("channel_id") String channelId,
        boolean boosting,
        @JsonProperty("donor_tier") int donorTier,
        @JsonProperty("message_length") Integer messageLength,
        @JsonProperty("channel_message_count") Integer channelMessageCount
) {
}
