package org.camelia.studio.gachamelia.commands.personnage;

import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;
import org.junit.jupiter.api.Test;

import java.util.List;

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
        assertThat(HautsFaitsCommand.player(entry("*Étoile*"))).isEqualTo("**\\*Étoile\\***");
        assertThat(HautsFaitsCommand.player(entry("  "))).isEqualTo("<@7>");
        assertThat(HautsFaitsCommand.player(entry("✨".repeat(40)))).isEqualTo("**" + "✨".repeat(31) + "…**");
    }

    @Test
    void fieldListsPositionsFromMedalsToNumbers() {
        List<ProgressionRecordsEnvelope.Entry> entries = List.of(
                new ProgressionRecordsEnvelope.Entry(1, 1_250_000, "1", "Un", null),
                new ProgressionRecordsEnvelope.Entry(4, 10, "4", "Quatre", "invalide")
        );

        assertThat(HautsFaitsCommand.fieldValue(entries, false, "XP"))
                .isEqualTo("🥇 **Un** — 1 250 000 XP\n4. **Quatre** — 10 XP");
        assertThat(HautsFaitsCommand.fieldValue(List.of(), true, "XP")).isEqualTo("—");
    }

    private static ProgressionRecordsEnvelope.Entry entry(String name) {
        return new ProgressionRecordsEnvelope.Entry(1, 1, "7", name, null);
    }
}
