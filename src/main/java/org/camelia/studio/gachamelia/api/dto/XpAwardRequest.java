package org.camelia.studio.gachamelia.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record XpAwardRequest(
        String source,
        @JsonProperty("channel_id") String channelId,
        boolean boosting,
        @JsonProperty("role_ids") List<String> roleIds,
        @JsonProperty("message_length") Integer messageLength,
        @JsonProperty("channel_message_count") Integer channelMessageCount,
        @JsonProperty("mention_penalty") Boolean mentionPenalty,
        @JsonProperty("display_name") String displayName,
        Boolean solo,
        Boolean streaming
) {
}
