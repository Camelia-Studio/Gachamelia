package org.camelia.studio.gachamelia.listeners;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MessageXpListenerTest {
    private static final Instant NOW = Instant.parse("2026-12-03T19:00:00Z");

    @Test
    void appliesTwentySecondsAfterTheLastMessageOrAllowsAnotherUser() {
        var history = new MessageXpListener.ChannelHistory();
        history.seed(entry(1, 10, true, 0));

        assertThat(history.record(entry(2, 10, true, 19), 0)).isNegative();
        assertThat(history.record(entry(3, 10, true, 39), 0)).isEqualTo(2);
        assertThat(history.record(entry(4, 99, false, 40), 0)).isEqualTo(3);
        assertThat(history.record(entry(5, 10, true, 41), 0)).isNegative();
        assertThat(history.record(entry(6, 20, true, 42), 0)).isEqualTo(5);
        assertThat(history.record(entry(7, 10, true, 43), 0)).isEqualTo(6);
    }

    @Test
    void rejectsOnlyTheImmediateReplyAndNeverCountsTheCurrentMessageTwice() {
        var history = new MessageXpListener.ChannelHistory();
        assertThat(history.record(entry(1, 10, true, 0), 0)).isZero();
        assertThat(history.record(entry(2, 20, true, 1), 1)).isNegative();
        assertThat(history.record(entry(3, 10, true, 2), 1)).isEqualTo(2);
        assertThat(history.record(entry(3, 10, true, 2), 1)).isNegative();
        assertThat(history.record(entry(4, 20, true, 3), 0)).isEqualTo(3);
    }

    @Test
    void onlyCountsPreviousMessagesWithin168HoursAndStopsAtTheCoefficientFloor() {
        long week = Duration.ofHours(168).toSeconds();
        var history = new MessageXpListener.ChannelHistory();
        history.seed(entry(2, 10, true, -week));
        history.seed(entry(1, 10, true, -week - 1));

        assertThat(history.record(entry(3, 20, true, 0), 0)).isEqualTo(1);
        for (long id = 4; id < 300; ++id) {
            history.record(entry(id, 20, true, id), 0);
        }
        assertThat(history.record(entry(300, 10, true, 300), 0)).isEqualTo(286);
    }

    @Test
    void ignoresCommandsEmojiAndMediaWhenThereIsNoText() {
        var prefixes = List.of("!", "?");
        for (var content : List.of("", " \n ", "🎉", "ℹ️", "1️⃣", "<:hello:123>", "🎉 <:hello:123>",
                "https://media.tenor.com/abcdefgh/my-gif.gif", "https://cdn.example.org/file.png?size=128",
                " /help", "!play song", "?config")) {
            assertThat(MessageXpListener.hasEligibleText(content, prefixes)).as(content).isFalse();
        }
        assertThat(MessageXpListener.hasEligibleText("Bon retour ! 🎉", prefixes)).isTrue();
        assertThat(MessageXpListener.hasEligibleText("https://example.org/article", prefixes)).isTrue();
        assertThat(MessageXpListener.hasEligibleText("Avec un GIF https://media.tenor.com/abc.gif", prefixes)).isTrue();
    }

    private MessageXpListener.Entry entry(long id, long author, boolean human, long seconds) {
        return new MessageXpListener.Entry(id, author, human, NOW.plusSeconds(seconds));
    }
}
