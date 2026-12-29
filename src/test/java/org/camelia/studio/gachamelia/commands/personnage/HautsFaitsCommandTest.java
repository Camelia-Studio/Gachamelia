package org.camelia.studio.gachamelia.commands.personnage;

import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class HautsFaitsCommandTest {
    @Test
    void durationKeepsTheTwoLargestUnits() {
        assertThat(HautsFaitsCommand.duration(40)).isEqualTo("40 s");
        assertThat(HautsFaitsCommand.duration(12 * 60 + 5)).isEqualTo("12 min");
        assertThat(HautsFaitsCommand.duration(8100)).isEqualTo("2 h 15 min");
        assertThat(HautsFaitsCommand.duration(3 * 86400 + 59)).isEqualTo("3 j");
        assertThat(HautsFaitsCommand.duration(3 * 86400 + 4 * 3600 + 600)).isEqualTo("3 j 4 h");
    }

    @Test
    void playerNamesAreEscapedAndShortened() {
        assertThat(HautsFaitsCommand.player(entry("*Étoile*"), 32)).isEqualTo("**\\*Étoile\\***");
        assertThat(HautsFaitsCommand.player(entry("  "), 32)).isEqualTo("<@7>");
        assertThat(HautsFaitsCommand.player(entry("✨".repeat(40)), 32)).isEqualTo("**" + "✨".repeat(31) + "…**");
    }

    @Test
    void fullBoardStaysWithinTheDiscordTextLimit() {
        Map<String, List<ProgressionRecordsEnvelope.Entry>> records = new HashMap<>();
        records.put("total_xp", entries(5));
        for (HautsFaitsCommand.Passage passage : HautsFaitsCommand.PASSAGES) {
            records.put(passage.key(), entries(3));
            records.put("first_" + passage.key(), entries(1));
        }
        var periods = new ProgressionRecordsEnvelope.Periods(Integer.MAX_VALUE, Integer.MAX_VALUE);
        var channels = IntStream.range(0, 5)
                .mapToObj(index -> new ProgressionRecordsEnvelope.Channel("1234567890123456789", Integer.MAX_VALUE))
                .toList();
        var envelope = new ProgressionRecordsEnvelope(records,
                new ProgressionRecordsEnvelope.Stats(periods, periods, periods, channels));

        List<String> texts = HautsFaitsCommand.texts(envelope, "*".repeat(100), "<:experience:1234567890123456789>",
                "Gachamélia v10.10.10 « " + "a".repeat(80) + " »");

        assertThat(texts.stream().mapToInt(String::length).sum()).isLessThanOrEqualTo(HautsFaitsCommand.TEXT_MAX_LENGTH);
    }

    /** Pires pseudos : 32 caractères tous échappés par le markdown. */
    private static List<ProgressionRecordsEnvelope.Entry> entries(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(position -> new ProgressionRecordsEnvelope.Entry(position, 999L * 86400 + 82800, "1234567890123456789",
                        "*".repeat(32), "2026-12-08T21:30:00+01:00"))
                .toList();
    }

    private static ProgressionRecordsEnvelope.Entry entry(String name) {
        return new ProgressionRecordsEnvelope.Entry(1, 1, "7", name, null);
    }
}
