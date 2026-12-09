package org.camelia.studio.gachamelia.listeners;

import jakarta.annotation.Nonnull;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageType;
import net.dv8tion.jda.api.entities.channel.concrete.ThreadChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.channel.ChannelDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageBulkDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.SessionDisconnectEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.camelia.studio.gachamelia.services.XpAwardService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class MessageXpListener extends ListenerAdapter {
    private static final Logger logger = LoggerFactory.getLogger(MessageXpListener.class);
    private static final Duration ACTIVITY_WINDOW = Duration.ofHours(168);
    private static final Duration COOLDOWN = Duration.ofSeconds(20);
    private static final int ACTIVITY_LIMIT = 286;
    private static final Pattern TEXTLESS_MARKUP = Pattern.compile("<a?:[a-zA-Z0-9_]+:[0-9]+>|[0-9#*]\uFE0F?\u20E3");
    private static final Pattern MEDIA_LINK = Pattern.compile(
            "(?i)https?://(?:(?:[\\w-]+\\.)?(?:tenor\\.com|giphy\\.com)/\\S+|\\S+\\.(?:png|jpe?g|gif|webp|avif|mp4|webm|mov|mp3|wav|ogg)(?:[?#]\\S*)?)"
    );

    private static final Pattern USER_MENTION = Pattern.compile("<@!?([0-9]+)>");
    private static final Pattern ROLE_MENTION = Pattern.compile("<@&([0-9]+)>");

    private final XpAwardService awarder;
    private final Map<Long, CompletableFuture<ChannelHistory>> channels = new ConcurrentHashMap<>();

    public MessageXpListener(XpAwardService awarder) {
        this.awarder = awarder;
    }

    @Override
    public void onMessageReceived(@Nonnull MessageReceivedEvent event) {
        if (!event.isFromGuild()) {
            return;
        }
        var channelId = event.getChannel().getIdLong();
        var settings = awarder.settings(event.getGuild().getId()).orElse(null);
        var xpChannelId = xpChannelId(event.getChannel());
        if (settings == null || !settings.allows("message", xpChannelId)
                || !event.getGuild().getSelfMember().hasPermission(event.getGuildChannel(), Permission.MESSAGE_HISTORY)) {
            channels.remove(channelId);
            return;
        }

        var message = event.getMessage();
        var member = event.getMember();
        var penalty = mentionPenalty(message.getContentRaw(), message.getMentions().mentionsEveryone());
        var canEarnXp = member != null && penalty != MentionPenalty.NO_XP
                && isEligible(message, settings.excludedMessagePrefixes());
        var work = channels.compute(channelId, (id, previous) -> {
            if (previous == null && !canEarnXp) {
                return null;
            }
            var history = previous == null ? CompletableFuture.<ChannelHistory>completedFuture(null) : previous;
            return history.thenApplyAsync(current -> {
                var state = current == null ? loadHistory(message) : current;
                var reference = message.getMessageReference();
                long replyTo = message.getType() == MessageType.INLINE_REPLY && reference != null
                        ? reference.getMessageIdLong() : 0;
                int activity = state.record(Entry.from(message), replyTo);
                if (canEarnXp && activity >= 0) {
                    String text = message.getContentRaw().strip();
                    int length = text.codePointCount(0, text.length());
                    Thread.startVirtualThread(() -> awarder.awardMessage(event.getGuild(), member, xpChannelId, length, activity,
                            penalty == MentionPenalty.REDUCED));
                }
                return state;
            }, Thread::startVirtualThread);
        });
        if (work != null) {
            work.whenComplete((history, failure) -> {
                if (failure != null && channels.remove(channelId, work)) {
                    logger.warn("Impossible de lire l’historique XP du salon {}", channelId, failure);
                }
            });
        }
    }

    @Override
    public void onMessageDelete(@Nonnull MessageDeleteEvent event) {
        channels.remove(event.getChannel().getIdLong());
    }

    @Override
    public void onMessageBulkDelete(@Nonnull MessageBulkDeleteEvent event) {
        channels.remove(event.getChannel().getIdLong());
    }

    @Override
    public void onChannelDelete(@Nonnull ChannelDeleteEvent event) {
        channels.remove(event.getChannel().getIdLong());
    }

    @Override
    public void onSessionDisconnect(@Nonnull SessionDisconnectEvent event) {
        channels.clear();
    }

    /** Un fil (de salon ou de forum) hérite de l’autorisation de son salon parent. */
    static String xpChannelId(MessageChannel channel) {
        if (channel instanceof ThreadChannel thread) {
            return String.valueOf(thread.getParentChannel().getIdLong());
        }
        return channel.getId();
    }

    static boolean hasEligibleText(String content, List<String> excludedPrefixes) {
        String text = content.strip();
        if (text.startsWith("/") || excludedPrefixes.stream().anyMatch(text::startsWith)) {
            return false;
        }
        String withoutMedia = MEDIA_LINK.matcher(TEXTLESS_MARKUP.matcher(text).replaceAll("")).replaceAll("");
        return withoutMedia.codePoints().anyMatch(codePoint -> Character.isDigit(codePoint)
                || (Character.isLetter(codePoint) && !Character.isEmoji(codePoint)));
    }

    enum MentionPenalty { NONE, REDUCED, NO_XP }

    static MentionPenalty mentionPenalty(String content, boolean mentionsEveryone) {
        long users = USER_MENTION.matcher(content).results().map(match -> match.group(1)).distinct().count();
        long roles = ROLE_MENTION.matcher(content).results().map(match -> match.group(1)).distinct().count();
        if (mentionsEveryone || users >= 6 || roles >= 4) {
            return MentionPenalty.NO_XP;
        }
        return users >= 3 || roles >= 2 ? MentionPenalty.REDUCED : MentionPenalty.NONE;
    }

    private static boolean isEligible(Message message, List<String> excludedPrefixes) {
        return !message.getAuthor().isBot() && !message.isWebhookMessage()
                && (message.getType() == MessageType.DEFAULT || message.getType() == MessageType.INLINE_REPLY)
                && message.getPoll() == null && hasEligibleText(message.getContentRaw(), excludedPrefixes);
    }

    private static ChannelHistory loadHistory(Message message) {
        var history = new ChannelHistory();
        Instant cutoff = message.getTimeCreated().toInstant().minus(ACTIVITY_WINDOW);
        long before = message.getIdLong();
        while (history.recent.size() < ACTIVITY_LIMIT) {
            int limit = Math.min(100, ACTIVITY_LIMIT - history.recent.size());
            var page = message.getChannel().getHistoryBefore(before, limit).complete().getRetrievedHistory();
            for (Message previous : page) {
                var entry = Entry.from(previous);
                history.seed(entry);
                if (entry.time().isBefore(cutoff)) {
                    return history;
                }
            }
            if (page.size() < limit) {
                break;
            }
            before = page.getLast().getIdLong();
        }
        return history;
    }

    record Entry(long id, long author, boolean human, Instant time) {
        static Entry from(Message message) {
            return new Entry(message.getIdLong(), message.getAuthor().getIdLong(),
                    !message.getAuthor().isBot() && !message.isWebhookMessage(), message.getTimeCreated().toInstant());
        }
    }

    static final class ChannelHistory {
        private final Deque<Entry> recent = new ArrayDeque<>();
        private Entry last;
        private Entry lastHuman;

        void seed(Entry older) {
            recent.addFirst(older);
            if (last == null) {
                last = older;
            }
            if (lastHuman == null && older.human()) {
                lastHuman = older;
            }
        }

        int record(Entry current, long replyTo) {
            if (last != null && Long.compareUnsigned(current.id(), last.id()) <= 0) {
                return -1;
            }
            boolean immediateReply = last != null && last.id() == replyTo;
            boolean tooSoon = current.human() && lastHuman != null && lastHuman.author() == current.author()
                    && current.time().isBefore(lastHuman.time().plus(COOLDOWN));
            Instant cutoff = current.time().minus(ACTIVITY_WINDOW);
            while (!recent.isEmpty() && recent.getFirst().time().isBefore(cutoff)) {
                recent.removeFirst();
            }
            int activity = recent.size();
            recent.addLast(current);
            if (recent.size() > ACTIVITY_LIMIT) {
                recent.removeFirst();
            }
            last = current;
            if (current.human()) {
                lastHuman = current;
            }
            return immediateReply || tooSoon ? -1 : activity;
        }
    }
}
