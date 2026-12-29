package org.camelia.studio.gachamelia.commands.personnage;

import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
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
    void namesKeepOnlyWhatCanBeDrawn() {
        assertThat(HautsFaitsImages.name(entry("✨ Nyx 🌙"))).isEqualTo("Nyx");
        assertThat(HautsFaitsImages.name(entry("Étoile"))).isEqualTo("Étoile");
        assertThat(HautsFaitsImages.name(entry("  "))).isEqualTo("Membre 7");
    }

    @Test
    void fullBoardDrawsOneImagePerSection() throws IOException {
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

        var tables = HautsFaitsImages.render(envelope, id -> "salon".repeat(40));

        assertThat(tables).extracting(HautsFaitsImages.Table::fileName)
                .containsExactly("activite.png", "xp-totale.png", "salons.png", "paliers.png", "constellations.png");
        for (HautsFaitsImages.Table table : tables) {
            assertThat(table.description()).hasSizeLessThanOrEqualTo(1024);
            var image = ImageIO.read(new ByteArrayInputStream(table.png()));
            assertThat(image.getWidth()).isEqualTo(HautsFaitsImages.WIDTH);
            assertThat(image.getHeight()).as(table.fileName()).isLessThanOrEqualTo(HautsFaitsImages.MAX_HEIGHT);
        }
    }

    @Test
    void emptyBoardWithAnOlderBackofficeStillDraws() {
        var tables = HautsFaitsImages.render(new ProgressionRecordsEnvelope(Map.of(), null), id -> id);

        assertThat(tables).extracting(HautsFaitsImages.Table::fileName)
                .containsExactly("xp-totale.png", "paliers.png", "constellations.png");
    }

    private static List<ProgressionRecordsEnvelope.Entry> entries(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(position -> new ProgressionRecordsEnvelope.Entry(position, 999L * 86400 + 82800, "1234567890123456789",
                        "W".repeat(32), "2026-12-08T21:30:00+01:00"))
                .toList();
    }

    private static ProgressionRecordsEnvelope.Entry entry(String name) {
        return new ProgressionRecordsEnvelope.Entry(1, 1, "7", name, null);
    }
}
