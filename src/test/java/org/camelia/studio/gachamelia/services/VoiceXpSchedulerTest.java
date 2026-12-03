package org.camelia.studio.gachamelia.services;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.GuildVoiceState;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Delayed;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class VoiceXpSchedulerTest {
    @Test
    void requiresTwoHumansAndRestartsAFullPeriodAfterTheMicrophoneWasMuted() throws InterruptedException {
        var executor = new ManualScheduler();
        var awarded = new CountDownLatch(1);
        var mute = new AtomicBoolean(false);
        var guild = proxy(Guild.class, name -> switch (name) {
            case "getIdLong" -> 1L;
            case "getId" -> "1";
            default -> null;
        });
        var player = member(2, false, mute, guild);
        var companion = member(3, false, new AtomicBoolean(true), guild);
        var bot = member(4, true, new AtomicBoolean(false), guild);
        var occupants = new AtomicReference<>(List.of(player, bot));
        var channel = proxy(AudioChannel.class, name -> switch (name) {
            case "getIdLong" -> 5L;
            case "getId" -> "5";
            case "getGuild" -> guild;
            case "getMembers" -> occupants.get();
            default -> null;
        });
        var scheduler = new VoiceXpScheduler((guildId, channelId) -> true, (room, member) -> {
            assertThat(member).isSameAs(player);
            awarded.countDown();
        }, executor);

        try {
            scheduler.reconcile(channel);
            assertThat(executor.tasks).isEmpty();

            occupants.set(List.of(player, companion, bot));
            scheduler.reconcile(channel);
            assertThat(executor.tasks).hasSize(1);
            var beforeMute = executor.tasks.getFirst();
            assertThat(beforeMute.getDelay(TimeUnit.MINUTES)).isEqualTo(5);

            mute.set(true);
            scheduler.reconcile(channel);
            assertThat(beforeMute.isCancelled()).isTrue();

            mute.set(false);
            scheduler.reconcile(channel);
            assertThat(executor.tasks).hasSize(2);
            beforeMute.callback.run();
            assertThat(executor.tasks).hasSize(2);
            assertThat(awarded.getCount()).isOne();

            executor.tasks.getLast().run();
            assertThat(awarded.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(executor.tasks).hasSize(3);

            occupants.set(List.of(player));
            scheduler.reconcile(channel);
            assertThat(executor.tasks.getLast().isCancelled()).isTrue();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void recognizesTheFourDiscordDonorRoles() {
        assertThat(XpAwardService.donorTier("Le Potionnier Amateur")).isEqualTo(1);
        assertThat(XpAwardService.donorTier("Le Pixel Artiste Philanthrope")).isEqualTo(2);
        assertThat(XpAwardService.donorTier("Le Joueur Engagé ")).isEqualTo(3);
        assertThat(XpAwardService.donorTier("Le Gardien de la Sagesse")).isEqualTo(4);
        assertThat(XpAwardService.donorTier("Donateur")).isZero();
    }

    private Member member(long id, boolean bot, AtomicBoolean mute, Guild guild) {
        var user = proxy(User.class, name -> "isBot".equals(name) ? bot : null);
        var voice = proxy(GuildVoiceState.class, name -> switch (name) {
            case "isMuted" -> mute.get();
            case "isDeafened", "isSuppressed" -> false;
            default -> null;
        });
        var jda = proxy(JDA.class, name -> "getStatus".equals(name) ? JDA.Status.CONNECTED : null);
        return proxy(Member.class, name -> switch (name) {
            case "getIdLong" -> id;
            case "getGuild" -> guild;
            case "getUser" -> user;
            case "getVoiceState" -> voice;
            case "getJDA" -> jda;
            default -> null;
        });
    }

    private static <T> T proxy(Class<T> type, Function<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> type.getSimpleName();
            default -> values.apply(method.getName());
        }));
    }

    private static final class ManualScheduler extends ScheduledThreadPoolExecutor {
        private final List<ManualTask> tasks = new ArrayList<>();

        private ManualScheduler() {
            super(1);
        }

        @Override
        public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
            var task = new ManualTask(command, unit.toMillis(delay));
            tasks.add(task);
            return task;
        }
    }

    private static final class ManualTask extends FutureTask<Void> implements ScheduledFuture<Void> {
        private final Runnable callback;
        private final long delayMillis;

        private ManualTask(Runnable callback, long delayMillis) {
            super(callback, null);
            this.callback = callback;
            this.delayMillis = delayMillis;
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return unit.convert(delayMillis, TimeUnit.MILLISECONDS);
        }

        @Override
        public int compareTo(Delayed other) {
            return Long.compare(delayMillis, other.getDelay(TimeUnit.MILLISECONDS));
        }
    }
}
