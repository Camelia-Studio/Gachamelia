package org.camelia.studio.gachamelia.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.camelia.studio.gachamelia.api.dto.ApiCatalogue;
import org.camelia.studio.gachamelia.api.dto.ApiUser;
import org.camelia.studio.gachamelia.api.dto.XpAwardEnvelope;
import org.camelia.studio.gachamelia.api.dto.XpAwardRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProgressionContractTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsPerGuildProgressionAndAwardResponse() throws Exception {
        ApiCatalogue catalogue = mapper.readValue("""
                {"ranks":[],"roles":[],"stats":[],"elements":[],"progression":{
                  "rank_ids":[1,2,3,4,5],"thresholds":[10000,150000,450000,960000],
                  "quarter_percentages":[20,40,60,80],"constellation_threshold":1111111,
                  "message_xp":7,"voice_xp":15,"voice_interval_minutes":5,
                  "message_channel_ids":["123"],"voice_channel_ids":["456"]}}
                """, ApiCatalogue.class);
        assertThat(catalogue.progression().configured()).isTrue();
        assertThat(catalogue.progression().voiceIntervalMinutes()).isEqualTo(5);
        assertThat(catalogue.progression().excludedMessagePrefixes()).isEmpty();
        assertThat(catalogue.progression().allows("message", "123")).isTrue();
        assertThat(catalogue.progression().allows("message", "456")).isFalse();
        assertThat(catalogue.progression().allows("voice", "456")).isTrue();

        XpAwardEnvelope award = mapper.readValue("""
                {"progression":{"gain":7,"rank_ups":[2],"new_constellations":0,"quarter":0},
                 "user":{"id":1,"discord_id":"42","rank":null,"role":null,"elements":[],"stats":[],
                         "progression":{"xp":3,"total_xp":13,"constellations":0}}}
                """, XpAwardEnvelope.class);
        assertThat(award.progression().rankUps()).containsExactly(2);
        assertThat(award.user().progression()).isEqualTo(new ApiUser.Progression(3, 13, 0));
    }

    @Test
    void serializesOnlyTheFactsApplicableToTheAwardSource() {
        var message = mapper.valueToTree(new XpAwardRequest("message", "123", true, List.of("987654321012345678", "123456789012345678"), 100, 286, true, "Astrée", null, null));
        assertThat(message.path("source").asText()).isEqualTo("message");
        assertThat(message.path("channel_id").asText()).isEqualTo("123");
        assertThat(message.path("boosting").asBoolean()).isTrue();
        assertThat(message.path("role_ids").get(0).asText()).isEqualTo("987654321012345678");
        assertThat(message.path("role_ids").get(1).asText()).isEqualTo("123456789012345678");
        assertThat(message.path("message_length").asInt()).isEqualTo(100);
        assertThat(message.path("channel_message_count").asInt()).isEqualTo(286);
        assertThat(message.path("mention_penalty").asBoolean()).isTrue();
        assertThat(message.path("display_name").asText()).isEqualTo("Astrée");

        var voice = mapper.valueToTree(new XpAwardRequest("voice", "456", false, List.of(), null, null, null, null, true, false));
        assertThat(voice.has("display_name")).isFalse();
        assertThat(voice.has("message_length")).isFalse();
        assertThat(voice.has("mention_penalty")).isFalse();
        assertThat(voice.has("channel_message_count")).isFalse();
        assertThat(voice.has("boosting")).isTrue();
        assertThat(voice.path("role_ids").isArray()).isTrue();
        assertThat(voice.path("role_ids").isEmpty()).isTrue();
    }
}
