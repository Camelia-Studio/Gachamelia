package org.camelia.studio.gachamelia.services;

import jakarta.annotation.Nonnull;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.guild.GuildLeaveEvent;
import net.dv8tion.jda.api.events.guild.GuildUnavailableEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceDeafenEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceMuteEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceStreamEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceSuppressEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.events.session.SessionDisconnectEvent;
import net.dv8tion.jda.api.events.session.ShutdownEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiPredicate;

public final class VoiceXpScheduler extends ListenerAdapter {
    private static final Logger logger = LoggerFactory.getLogger(VoiceXpScheduler.class);
    static final int PERIOD_MINUTES = 5;

    /** Attribution d'une période complète, avec les conditions dans lesquelles elle s'est déroulée. */
    @FunctionalInterface
    interface Award {
        void accept(AudioChannel channel, Member member, boolean solo, boolean streaming);
    }

    private final BiPredicate<String, String> allowedChannel;
    private final Award award;
    private final ScheduledThreadPoolExecutor executor;
    private final Map<VoiceMember, Period> periods = new HashMap<>();

    public VoiceXpScheduler(XpAwardService awarder) {
        this((guildId, channelId) -> awarder.allowedChannel(guildId, "voice", channelId),
                (channel, member, solo, streaming) -> awarder.awardVoice(channel.getGuild(), member, channel.getId(), solo, streaming),
                new ScheduledThreadPoolExecutor(1, task -> {
                    Thread thread = new Thread(task, "gachamelia-voice-xp");
                    thread.setDaemon(true);
                    return thread;
                }));
    }

    VoiceXpScheduler(BiPredicate<String, String> allowedChannel, Award award,
                     ScheduledThreadPoolExecutor executor) {
        this.allowedChannel = allowedChannel;
        this.award = award;
        this.executor = executor;
        executor.setRemoveOnCancelPolicy(true);
    }

    public void start(JDA jda) {
        executor.scheduleWithFixedDelay(() -> scan(jda), 0, 30, TimeUnit.SECONDS);
    }

    @Override
    public synchronized void onGuildVoiceUpdate(@Nonnull GuildVoiceUpdateEvent event) {
        var key = VoiceMember.from(event.getMember());
        var active = periods.remove(key);
        if (active != null) {
            active.task.cancel(false);
        }
        reconcile(event.getChannelLeft());
        reconcile(event.getChannelJoined());
    }

    @Override
    public synchronized void onGuildVoiceMute(@Nonnull GuildVoiceMuteEvent event) {
        updateMember(event.getMember());
    }

    @Override
    public synchronized void onGuildVoiceDeafen(@Nonnull GuildVoiceDeafenEvent event) {
        updateMember(event.getMember());
    }

    @Override
    public synchronized void onGuildVoiceStream(@Nonnull GuildVoiceStreamEvent event) {
        updateMember(event.getMember());
    }

    @Override
    public synchronized void onGuildVoiceSuppress(@Nonnull GuildVoiceSuppressEvent event) {
        updateMember(event.getMember());
    }

    @Override
    public synchronized void onGuildLeave(@Nonnull GuildLeaveEvent event) {
        clearGuild(event.getGuild().getIdLong());
    }

    @Override
    public synchronized void onGuildUnavailable(@Nonnull GuildUnavailableEvent event) {
        clearGuild(event.getGuild().getIdLong());
    }

    @Override
    public synchronized void onSessionDisconnect(@Nonnull SessionDisconnectEvent event) {
        clear();
    }

    @Override
    public synchronized void onShutdown(@Nonnull ShutdownEvent event) {
        clear();
        executor.shutdownNow();
    }

    private synchronized void scan(JDA jda) {
        try {
            if (jda.getStatus() != JDA.Status.CONNECTED) {
                clear();
                return;
            }
            for (var guild : jda.getGuilds()) {
                guild.getVoiceChannels().forEach(this::reconcile);
                guild.getStageChannels().forEach(this::reconcile);
            }
        } catch (RuntimeException exception) {
            clear();
            logger.warn("Impossible de vérifier l’éligibilité à l’XP vocal", exception);
        }
    }

    private void updateMember(Member member) {
        var voice = member.getVoiceState();
        if (voice != null) {
            reconcile(voice.getChannel());
        }
    }

    synchronized void reconcile(AudioChannel channel) {
        if (channel == null || executor.isShutdown()) {
            return;
        }
        var eligible = eligibleMembers(channel);
        periods.entrySet().removeIf(entry -> {
            if (entry.getValue().channelId != channel.getIdLong()
                    || eligible.stream().anyMatch(member -> member.getIdLong() == entry.getKey().userId())) {
                return false;
            }
            entry.getValue().task.cancel(false);
            return true;
        });
        boolean solo = isSolo(channel);
        for (Member member : eligible) {
            var key = VoiceMember.from(member);
            periods.computeIfAbsent(key, ignored -> schedule(channel, member, key)).observe(solo, isStreaming(member));
        }
    }

    private List<Member> eligibleMembers(AudioChannel channel) {
        if (!allowedChannel.test(channel.getGuild().getId(), channel.getId())) {
            return List.of();
        }
        return humans(channel).stream().filter(VoiceXpScheduler::hasOpenAudio).toList();
    }

    private static List<Member> humans(AudioChannel channel) {
        return channel.getMembers().stream().filter(member -> !member.getUser().isBot()).toList();
    }

    private static boolean isSolo(AudioChannel channel) {
        return humans(channel).size() < 2;
    }

    private static boolean isStreaming(Member member) {
        var state = member.getVoiceState();
        return state != null && state.isStream();
    }

    static boolean hasOpenAudio(Member member) {
        var state = member.getVoiceState();
        return state != null && !state.isMuted() && !state.isDeafened() && !state.isSuppressed();
    }

    private Period schedule(AudioChannel channel, Member member, VoiceMember key) {
        var period = new Period(channel.getIdLong(), isStreaming(member));
        period.task = executor.schedule(() -> completePeriod(channel, member, key, period), PERIOD_MINUTES, TimeUnit.MINUTES);
        return period;
    }

    private synchronized void completePeriod(AudioChannel channel, Member member, VoiceMember key, Period period) {
        if (!periods.remove(key, period)) {
            return;
        }
        if (member.getJDA().getStatus() != JDA.Status.CONNECTED || !eligibleMembers(channel).contains(member)) {
            return;
        }
        period.observe(isSolo(channel), isStreaming(member));
        var next = schedule(channel, member, key);
        next.observe(isSolo(channel), isStreaming(member));
        periods.put(key, next);
        boolean solo = period.solo;
        boolean streaming = period.streaming;
        // A failed HTTP response can follow a committed gain. Each observed period is submitted only once.
        Thread.startVirtualThread(() -> award.accept(channel, member, solo, streaming));
    }

    private void clearGuild(long guildId) {
        periods.entrySet().removeIf(entry -> {
            if (entry.getKey().guildId() != guildId) {
                return false;
            }
            entry.getValue().task.cancel(false);
            return true;
        });
    }

    private void clear() {
        periods.values().forEach(period -> period.task.cancel(false));
        periods.clear();
    }

    private record VoiceMember(long guildId, long userId) {
        static VoiceMember from(Member member) {
            return new VoiceMember(member.getGuild().getIdLong(), member.getIdLong());
        }
    }

    private static final class Period {
        private final long channelId;
        private ScheduledFuture<?> task;
        // Une période garde la condition la moins favorable observée : arriver à la dernière minute
        // ne change pas le gain, et le bonus de stream demande un partage sur toute la durée.
        private boolean solo;
        private boolean streaming;

        private Period(long channelId, boolean streaming) {
            this.channelId = channelId;
            this.streaming = streaming;
        }

        private void observe(boolean aloneNow, boolean streamingNow) {
            solo |= aloneNow;
            streaming &= streamingNow;
        }
    }
}
