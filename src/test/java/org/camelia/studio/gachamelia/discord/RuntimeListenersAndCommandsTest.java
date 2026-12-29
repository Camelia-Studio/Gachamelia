package org.camelia.studio.gachamelia.discord;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.RoleColors;
import net.dv8tion.jda.api.entities.SelfUser;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.unions.MessageChannelUnion;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.mediagallery.MediaGallery;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.tree.ComponentTree;
import net.dv8tion.jda.api.entities.emoji.RichCustomEmoji;
import net.dv8tion.jda.api.events.emoji.EmojiAddedEvent;
import net.dv8tion.jda.api.events.emoji.EmojiRemovedEvent;
import net.dv8tion.jda.api.events.emoji.update.EmojiUpdateNameEvent;
import net.dv8tion.jda.api.events.emoji.update.EmojiUpdateRolesEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleAddEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.requests.RestAction;
import net.dv8tion.jda.api.requests.restaction.AuditableRestAction;
import net.dv8tion.jda.api.requests.restaction.CommandListUpdateAction;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import net.dv8tion.jda.api.requests.restaction.WebhookMessageEditAction;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.api.ApiException;
import org.camelia.studio.gachamelia.api.dto.ApiCatalogue;
import org.camelia.studio.gachamelia.api.dto.ApiCatalogueValidation;
import org.camelia.studio.gachamelia.api.dto.ApiDiscordServer;
import org.camelia.studio.gachamelia.api.dto.ApiElement;
import org.camelia.studio.gachamelia.api.dto.ApiEmoji;
import org.camelia.studio.gachamelia.api.dto.ApiMessage;
import org.camelia.studio.gachamelia.api.dto.ApiRank;
import org.camelia.studio.gachamelia.api.dto.ApiRole;
import org.camelia.studio.gachamelia.api.dto.ApiRoleStat;
import org.camelia.studio.gachamelia.api.dto.ApiServerSettings;
import org.camelia.studio.gachamelia.api.dto.ApiStat;
import org.camelia.studio.gachamelia.api.dto.ApiUser;
import org.camelia.studio.gachamelia.api.dto.ApiUserStat;
import org.camelia.studio.gachamelia.api.dto.CatalogueEnvelope;
import org.camelia.studio.gachamelia.api.dto.UserEnvelope;
import org.camelia.studio.gachamelia.commands.personnage.FichePersoCommand;
import org.camelia.studio.gachamelia.services.WelcomeService;
import org.camelia.studio.gachamelia.commands.personnage.HautsFaitsCommand;
import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;
import org.camelia.studio.gachamelia.listeners.GuildEmojiListener;
import org.camelia.studio.gachamelia.listeners.GuildMemberJoinListener;
import org.camelia.studio.gachamelia.listeners.GuildMemberLeaveListener;
import org.camelia.studio.gachamelia.listeners.GuildMemberRoleChangeListener;
import org.camelia.studio.gachamelia.managers.CommandManager;
import org.camelia.studio.gachamelia.services.CatalogueMessageService;
import org.camelia.studio.gachamelia.services.GuildCatalogueCache;
import org.camelia.studio.gachamelia.services.GuildEmojiRefreshDebouncer;
import org.camelia.studio.gachamelia.services.GuildRuntimeCoordinator;
import org.camelia.studio.gachamelia.services.ManualScheduledExecutor;
import org.camelia.studio.gachamelia.services.QuickLeaveTracker;
import org.camelia.studio.gachamelia.utils.RuntimeConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.lang.reflect.Proxy;
import java.util.random.RandomGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class RuntimeListenersAndCommandsTest {
    private static final Instant MEMBER_JOINED_AT = Instant.parse("2026-07-07T10:15:30Z");
    private static final Instant LONG_AFTER_JOIN = MEMBER_JOINED_AT.plus(Duration.ofDays(30));

    @Test
    void commandManagerRegistersGlobalCommands() {
        List<Collection<? extends CommandData>> registeredCommands = new ArrayList<>();
        JDA jda = jdaForCommandRegistration(registeredCommands);

        CommandManager manager = new CommandManager(
                new RecordingBotApiService(sampleUserEnvelope()),
                coordinatorWith(sampleCatalogue("10", "11", "12")),
                new CatalogueMessageService(RandomGenerator.getDefault())
        );

        manager.registerCommands(jda);

        assertThat(registeredCommands).hasSize(1);
        assertThat(registeredCommands.getFirst())
                .extracting(CommandData::getName)
                .containsExactly("bienvenue", "ficheperso", "hautsfaits", "ping");
    }

    @Test
    void hautsFaitsPostsTheServerBoardWithALinkToTheBackofficePage() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        botApiService.records = new ProgressionRecordsEnvelope(Map.of(
                "total_xp", List.of(
                        new ProgressionRecordsEnvelope.Entry(1, 18250, "7", "Astrée", "2026-12-08T21:30:00+01:00"),
                        new ProgressionRecordsEnvelope.Entry(2, 9000, "42", null, "2026-12-09T10:00:00+01:00")
                ),
                "rank_1_to_2", List.of(new ProgressionRecordsEnvelope.Entry(1, 93780, "8", "Lys", "2026-12-07T08:00:00+01:00")),
                "first_rank_1_to_2", List.of(new ProgressionRecordsEnvelope.Entry(1, 1796000000, "7", "Astrée", "2026-12-01T08:00:00+01:00"))
        ), new ProgressionRecordsEnvelope.Stats(
                new ProgressionRecordsEnvelope.Periods(12, 31),
                new ProgressionRecordsEnvelope.Periods(140, 118),
                new ProgressionRecordsEnvelope.Periods(1430, 1105),
                List.of(new ProgressionRecordsEnvelope.Channel("555", 48210))
        ), null);
        HautsFaitsCommand command = new HautsFaitsCommand(botApiService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of(), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        command.execute(slashCommandEvent("hautsfaits", guild, member, null, capturedMessages));

        assertThat(botApiService.lastRecordsGuildId).isEqualTo("guild-1");
        assertThat(capturedMessages.sentContainers).hasSize(1);
        ComponentTree tree = ComponentTree.of(List.of(capturedMessages.sentContainers.getFirst()));
        StringBuilder text = new StringBuilder();
        for (Object display : tree.findAll(TextDisplay.class)) {
            text.append(((TextDisplay) display).getContent()).append('\n');
        }
        assertThat(text.toString()).contains("## Hauts-faits de Gachamélia");
        StringBuilder tables = new StringBuilder();
        for (Object gallery : tree.findAll(MediaGallery.class)) {
            for (var item : ((MediaGallery) gallery).getItems()) {
                tables.append(item.getDescription()).append('\n');
            }
        }
        assertThat(tables.toString().replace('\u00a0', ' '))
                .contains("Membres actifs : 12, 31.")
                .contains("1. Astrée : 18 250 XP.")
                .contains("2. Membre 42 : 9 000 XP.")
                .contains("1. salon masqué : 48 210 XP.")
                .contains("1★ → 2★ : premier Astrée 01/12/26; plus rapide Lys en 1 j 2 h.")
                .contains("Pas encore réussis : 2★ → 3★");
        assertThat(tree.findAll(Button.class).stream().map(button -> ((Button) button).getUrl()).toList())
                .containsExactly("https://example.test/gachamelia/app/serveurs/guild-1/hauts-faits");
        assertThat(capturedMessages.editedOriginalMessages).containsExactly("Tableau des hauts-faits du serveur");
    }

    @Test
    void welcomeCanBeReplayedForAMemberWhoArrivedWhileTheBotWasDown() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        WelcomeService welcomeService = new WelcomeService(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12")),
                new CatalogueMessageService(RandomGenerator.getDefault()), new QuickLeaveTracker());
        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.ORANGE)),
                Map.of("10", textChannel("10", capturedMessages)), capturedMessages, null);
        Member newcomer = member("user-2", "Nouveau", guild, List.of());

        assertThat(welcomeService.welcome(newcomer, false)).isEqualTo(WelcomeService.Result.SENT);

        assertThat(botApiService.lastEnsureUserId).isEqualTo("user-2");
        assertThat(capturedMessages.sentEmbeds).hasSize(1);
        assertThat(capturedMessages.sentEmbeds.getFirst().getTitle()).isEqualTo("Nouveau vient d'être invoqué !");
        assertThat(capturedMessages.roleAssignments).hasSize(1);
    }

    @Test
    void hautsFaitsEditsOriginalWhenApiFails() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        botApiService.recordsFailure = new ApiException(404, "server_not_found", "boom");
        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of(), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        new HautsFaitsCommand(botApiService).execute(slashCommandEvent("hautsfaits", guild, member, null, capturedMessages));

        assertThat(capturedMessages.sentContainers).isEmpty();
        assertThat(capturedMessages.editedOriginalMessages).containsExactly("Les hauts-faits n'ont pas pu être chargés");
    }

    @Test
    void fichePersoUsesApiPayloadScopedByGuild() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue("10", "11", "12"));
        FichePersoCommand command = new FichePersoCommand(botApiService, coordinator);

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.ORANGE)), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        SlashCommandInteractionEvent event = slashCommandEvent("ficheperso", guild, member, null, capturedMessages);

        command.execute(event);

        assertThat(botApiService.ensureUserCalls).isEqualTo(1);
        assertThat(botApiService.lastEnsureGuildId).isEqualTo("guild-1");
        assertThat(botApiService.lastEnsureUserId).isEqualTo("user-1");
        assertThat(coordinator.executeRuntimeCalls).isEqualTo(1);
        assertThat(capturedMessages.sentEmbeds).hasSize(1);
        MessageEmbed embed = capturedMessages.sentEmbeds.getFirst();
        assertThat(embed.getDescription()).contains("- Force : **7** (7 + 0)");
        assertThat(embed.getDescription()).contains("- Emblème : **<:comete:20>**");
        assertThat(capturedMessages.editedOriginalMessages).containsExactly("Fiche de personnage de Melaine");
    }

    @Test
    void fichePersoEditsOriginalWhenApiFailsAfterDeferReply() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        botApiService.ensureUserFailure = new ApiException(502, "api_user_missing", "boom");
        FichePersoCommand command = new FichePersoCommand(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12")));

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.ORANGE)), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        SlashCommandInteractionEvent event = slashCommandEvent("ficheperso", guild, member, null, capturedMessages);

        command.execute(event);

        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(capturedMessages.editedOriginalMessages).containsExactly("La fiche de personnage n'a pas pu être chargée");
    }

    @Test
    void fichePersoExplainsWhenCatalogueIsMissing() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        FichePersoCommand command = new FichePersoCommand(botApiService, coordinatorWith(null));

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.ORANGE)), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        SlashCommandInteractionEvent event = slashCommandEvent("ficheperso", guild, member, null, capturedMessages);

        command.execute(event);

        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(capturedMessages.editedOriginalMessages)
                .containsExactly("Ce serveur n'est pas encore prêt pour Gachamélia.");
    }

    @Test
    void fichePersoExplainsWhenGuildIsNotReady() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(unreadyCatalogue("10", "11", "12"));
        FichePersoCommand command = new FichePersoCommand(botApiService, coordinator);

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.ORANGE)), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        command.execute(slashCommandEvent("ficheperso", guild, member, null, capturedMessages));

        assertThat(botApiService.ensureUserCalls).isZero();
        assertThat(coordinator.executeRuntimeCalls).isZero();
        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(capturedMessages.editedOriginalMessages)
                .containsExactly("Ce serveur n'est pas encore prêt pour Gachamélia.");
    }

    @Test
    void joinListenerUsesGuildCatalogueSettingsAndApiRank() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue("10", "11", "12"));
        GuildMemberJoinListener listener = new GuildMemberJoinListener(botApiService, coordinator, messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        TextChannel welcomeChannel = textChannel("10", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("10", welcomeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        GuildMemberJoinEvent event = new GuildMemberJoinEvent(jdaSelf(), 1L, member);

        listener.onGuildMemberJoin(event);

        assertThat(botApiService.ensureUserCalls).isEqualTo(1);
        assertThat(botApiService.lastEnsureGuildId).isEqualTo("guild-1");
        assertThat(coordinator.executeRuntimeCalls).isEqualTo(1);
        assertThat(capturedMessages.roleAssignments).containsExactly("user-1->99");
        assertThat(capturedMessages.sentEmbeds).hasSize(1);
        assertThat(capturedMessages.sentEmbeds.getFirst().getDescription())
                .contains("Bienvenue **Melaine**.")
                .doesNotContain("%username%");
        assertThat(capturedMessages.sentEmbeds.getFirst().getDescription()).contains("Rôle « Comète »");
    }

    @Test
    void joinListenerAssignsRankRoleWhenWelcomeChannelIsMissing() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        GuildMemberJoinListener listener = new GuildMemberJoinListener(botApiService, coordinatorWith(sampleCatalogue(null, "11", "12")), messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        GuildMemberJoinEvent event = new GuildMemberJoinEvent(jdaSelf(), 1L, member);

        listener.onGuildMemberJoin(event);

        assertThat(capturedMessages.roleAssignments).containsExactly("user-1->99");
        assertThat(capturedMessages.sentEmbeds).isEmpty();
    }

    @Test
    void joinListenerReturnsCleanlyWhenEnsureUserFails() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        botApiService.ensureUserFailure = new ApiException(502, "api_user_missing", "boom");
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        GuildMemberJoinListener listener = new GuildMemberJoinListener(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12")), messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        TextChannel welcomeChannel = textChannel("10", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("10", welcomeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        GuildMemberJoinEvent event = new GuildMemberJoinEvent(jdaSelf(), 1L, member);

        assertThatCode(() -> listener.onGuildMemberJoin(event)).doesNotThrowAnyException();
        assertThat(capturedMessages.roleAssignments).isEmpty();
        assertThat(capturedMessages.sentEmbeds).isEmpty();
    }

    @Test
    void memberListenersIgnoreUnreadyGuilds() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(unreadyCatalogue("10", "11", "12"));
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        GuildMemberJoinListener joinListener = new GuildMemberJoinListener(botApiService, coordinator, messageService);
        GuildMemberLeaveListener leaveListener = new GuildMemberLeaveListener(botApiService, coordinator, messageService);
        GuildMemberRoleChangeListener roleListener = new GuildMemberRoleChangeListener(botApiService, coordinator);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role staffRole = role("12", "Staff", Color.BLUE);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("12", staffRole), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of(staffRole));

        joinListener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));
        leaveListener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 2L, guild, member.getUser(), member));
        roleListener.onGuildMemberRoleAdd(new GuildMemberRoleAddEvent(jdaSelf(), 3L, member, List.of(staffRole)));

        assertThat(botApiService.ensureUserCalls).isZero();
        assertThat(botApiService.ensureStaffUserCalls).isZero();
        assertThat(coordinator.executeRuntimeCalls).isZero();
        assertThat(capturedMessages.sentEmbeds).isEmpty();
    }

    @Test
    void memberListenersIgnoreBotsByDefault() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue("10", "11", "12"));
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        GuildMemberJoinListener joinListener = new GuildMemberJoinListener(botApiService, coordinator, messageService);
        GuildMemberLeaveListener leaveListener = new GuildMemberLeaveListener(botApiService, coordinator, messageService);
        GuildMemberRoleChangeListener roleListener = new GuildMemberRoleChangeListener(botApiService, coordinator);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role staffRole = role("12", "Staff", Color.BLUE);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("12", staffRole), Map.of(), capturedMessages, null);
        Member member = member("bot-1", "DailyMuse", guild, List.of(staffRole), true);

        joinListener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));
        leaveListener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 2L, guild, member.getUser(), member));
        roleListener.onGuildMemberRoleAdd(new GuildMemberRoleAddEvent(jdaSelf(), 3L, member, List.of(staffRole)));

        assertThat(botApiService.ensureUserCalls).isZero();
        assertThat(botApiService.ensureStaffUserCalls).isZero();
        assertThat(coordinator.executeRuntimeCalls).isZero();
        assertThat(capturedMessages.sentEmbeds).isEmpty();
    }

    @Test
    void joinListenerSynchronizesBotsWhenEnabled() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue(null, "11", "12"));
        GuildMemberJoinListener listener = new GuildMemberJoinListener(
                botApiService,
                coordinator,
                new FixedCatalogueMessageService(Optional.empty()),
                true
        );

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of(), capturedMessages, null);
        Member member = member("bot-1", "DailyMuse", guild, List.of(), true);

        listener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));

        assertThat(botApiService.ensureUserCalls).isEqualTo(1);
        assertThat(coordinator.executeRuntimeCalls).isEqualTo(1);
        assertThat(capturedMessages.roleAssignments).containsExactly("bot-1->99");
    }

    @Test
    void joinListenerRechecksReadinessAfterRuntimeApiCall() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue("10", "11", "12"));
        coordinator.invalidateAfterRuntimeCall();
        GuildMemberJoinListener listener = new GuildMemberJoinListener(
                botApiService,
                coordinator,
                new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."))
        );

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        TextChannel welcomeChannel = textChannel("10", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("10", welcomeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        listener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));

        assertThat(botApiService.ensureUserCalls).isEqualTo(1);
        assertThat(coordinator.executeRuntimeCalls).isEqualTo(1);
        assertThat(capturedMessages.roleAssignments).isEmpty();
        assertThat(capturedMessages.sentEmbeds).isEmpty();
    }

    @Test
    void leaveListenerUsesByeChannelAndFormatsUsername() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("A bientôt %username%."));
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue("10", "11", "12"));
        GuildMemberLeaveListener listener = new GuildMemberLeaveListener(botApiService, coordinator, messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.CYAN);
        TextChannel byeChannel = textChannel("11", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("11", byeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        User user = member.getUser();
        GuildMemberRemoveEvent event = new GuildMemberRemoveEvent(jdaSelf(), 1L, guild, user, member);

        listener.onGuildMemberRemove(event);

        assertThat(botApiService.ensureUserCalls).isEqualTo(1);
        assertThat(botApiService.lastEnsureGuildId).isEqualTo("guild-1");
        assertThat(coordinator.executeRuntimeCalls).isEqualTo(1);
        assertThat(capturedMessages.sentEmbeds).hasSize(1);
        assertThat(capturedMessages.sentEmbeds.getFirst().getDescription())
                .isEqualTo("A bientôt <@user-1>.");
        assertThat(capturedMessages.sentEmbeds.getFirst().getTitle()).isEqualTo("Novice sortant");
    }

    @Test
    void leaveListenerFallsBackToPlainNameWhenMemberIsNotCached() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("A bientôt %username%."));
        GuildMemberLeaveListener listener = new GuildMemberLeaveListener(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12")), messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.CYAN);
        TextChannel byeChannel = textChannel("11", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("11", byeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        listener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 1L, guild, member.getUser(), null));

        assertThat(capturedMessages.sentEmbeds.getFirst().getDescription())
                .isEqualTo("A bientôt **Melaine**.");
    }

    @Test
    void leaveListenerMentionsMemberWhenNoByeMessageIsConfigured() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.empty());
        GuildMemberLeaveListener listener = new GuildMemberLeaveListener(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12")), messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.CYAN);
        TextChannel byeChannel = textChannel("11", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("11", byeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        listener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 1L, guild, member.getUser(), member));

        assertThat(capturedMessages.sentEmbeds.getFirst().getDescription())
                .isEqualTo("<@user-1> vient de quitter le serveur.");
    }

    @Test
    void leaveListenerUsesFallbackTitleWhenByeTitleIsBlank() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("A bientôt %username%."));
        GuildMemberLeaveListener listener = new GuildMemberLeaveListener(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12", "   ")), messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.CYAN);
        TextChannel byeChannel = textChannel("11", capturedMessages);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("11", byeChannel), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        listener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 1L, guild, member.getUser(), member));

        assertThat(capturedMessages.sentEmbeds.getFirst().getTitle()).isEqualTo("Au revoir, Melaine !");
    }

    @Test
    void leaveListenerReturnsCleanlyWhenCatalogueCacheIsMissing() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("A bientôt %username%."));
        GuildMemberLeaveListener listener = new GuildMemberLeaveListener(botApiService, coordinatorWith(null), messageService);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.CYAN);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());
        User user = member.getUser();
        GuildMemberRemoveEvent event = new GuildMemberRemoveEvent(jdaSelf(), 1L, guild, user, member);

        assertThatCode(() -> listener.onGuildMemberRemove(event)).doesNotThrowAnyException();
        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(capturedMessages.roleAssignments).isEmpty();
    }

    @Test
    void roleChangeListenerEnsuresStaffUserFromGuildSettings() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(sampleCatalogue("10", "11", "12"));
        GuildMemberRoleChangeListener listener = new GuildMemberRoleChangeListener(botApiService, coordinator);

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.GREEN);
        Role staffRole = role("12", "Staff", Color.BLUE);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole, "12", staffRole), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of(staffRole));
        GuildMemberRoleAddEvent event = new GuildMemberRoleAddEvent(jdaSelf(), 1L, member, List.of(staffRole));

        listener.onGuildMemberRoleAdd(event);

        assertThat(botApiService.ensureStaffUserCalls).isEqualTo(1);
        assertThat(botApiService.lastEnsureGuildId).isEqualTo("guild-1");
        assertThat(botApiService.lastEnsureUserId).isEqualTo("user-1");
        assertThat(coordinator.executeRuntimeCalls).isEqualTo(1);
        assertThat(capturedMessages.roleAssignments).containsExactly("user-1->99");
    }

    @Test
    void roleChangeListenerReturnsCleanlyWhenEnsureStaffUserFails() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        botApiService.ensureStaffUserFailure = new ApiException(502, "api_user_missing", "boom");
        GuildMemberRoleChangeListener listener = new GuildMemberRoleChangeListener(botApiService, coordinatorWith(sampleCatalogue("10", "11", "12")));

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.GREEN);
        Role staffRole = role("12", "Staff", Color.BLUE);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole, "12", staffRole), Map.of(), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of(staffRole));
        GuildMemberRoleAddEvent event = new GuildMemberRoleAddEvent(jdaSelf(), 1L, member, List.of(staffRole));

        assertThatCode(() -> listener.onGuildMemberRoleAdd(event)).doesNotThrowAnyException();
        assertThat(capturedMessages.roleAssignments).isEmpty();
    }

    @Test
    void quickLeaveFilterSilencesWelcomeAndByeForMembersLeavingWithinTheDelay() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(quickLeaveCatalogue(true));
        ManualScheduledExecutor scheduler = new ManualScheduledExecutor();
        QuickLeaveTracker tracker = new QuickLeaveTracker(scheduler);
        GuildMemberJoinListener joinListener = new GuildMemberJoinListener(botApiService, coordinator, messageService, false, tracker);
        GuildMemberLeaveListener leaveListener = new GuildMemberLeaveListener(botApiService, coordinator, messageService, false, tracker, Clock.fixed(LONG_AFTER_JOIN, ZoneOffset.UTC));

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("10", textChannel("10", capturedMessages), "11", textChannel("11", capturedMessages)), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        joinListener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));

        assertThat(capturedMessages.roleAssignments).containsExactly("user-1->99");
        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(scheduler.scheduledDelaysMillis()).containsExactly(Duration.ofMinutes(7).toMillis());

        leaveListener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 2L, guild, member.getUser(), member));
        scheduler.runDueTasks();

        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(botApiService.ensureUserCalls).isEqualTo(1);
    }

    @Test
    void quickLeaveFilterDelaysWelcomeAndKeepsByeForMembersWhoStayed() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(quickLeaveCatalogue(true));
        ManualScheduledExecutor scheduler = new ManualScheduledExecutor();
        QuickLeaveTracker tracker = new QuickLeaveTracker(scheduler);
        GuildMemberJoinListener joinListener = new GuildMemberJoinListener(botApiService, coordinator, messageService, false, tracker);
        GuildMemberLeaveListener leaveListener = new GuildMemberLeaveListener(botApiService, coordinator, messageService, false, tracker, Clock.fixed(LONG_AFTER_JOIN, ZoneOffset.UTC));

        CapturedMessages capturedMessages = new CapturedMessages();
        Role rankRole = role("99", "Novice", Color.PINK);
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", rankRole), Map.of("10", textChannel("10", capturedMessages), "11", textChannel("11", capturedMessages)), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        joinListener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));
        assertThat(capturedMessages.sentEmbeds).isEmpty();

        scheduler.runDueTasks();
        assertThat(capturedMessages.sentEmbeds).hasSize(1);
        assertThat(capturedMessages.sentEmbeds.getFirst().getDescription()).contains("Bienvenue **Melaine**.");

        leaveListener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 2L, guild, member.getUser(), member));

        assertThat(capturedMessages.sentEmbeds).hasSize(2);
        assertThat(capturedMessages.sentEmbeds.getLast().getTitle()).isEqualTo("Novice sortant");
    }

    @Test
    void quickLeaveFilterUsesJoinDateWhenArrivalWasNotTracked() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("A bientôt %username%."));
        RecordingGuildRuntimeCoordinator coordinator = coordinatorWith(quickLeaveCatalogue(true));
        Clock twoMinutesAfterJoin = Clock.fixed(MEMBER_JOINED_AT.plus(Duration.ofMinutes(2)), ZoneOffset.UTC);
        GuildMemberLeaveListener leaveListener = new GuildMemberLeaveListener(botApiService, coordinator, messageService, false, new QuickLeaveTracker(new ManualScheduledExecutor()), twoMinutesAfterJoin);

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.CYAN)), Map.of("11", textChannel("11", capturedMessages)), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        leaveListener.onGuildMemberRemove(new GuildMemberRemoveEvent(jdaSelf(), 1L, guild, member.getUser(), member));

        assertThat(capturedMessages.sentEmbeds).isEmpty();
        assertThat(botApiService.ensureUserCalls).isZero();
    }

    @Test
    void disabledQuickLeaveFilterKeepsImmediateWelcome() {
        RecordingBotApiService botApiService = new RecordingBotApiService(sampleUserEnvelope());
        CatalogueMessageService messageService = new FixedCatalogueMessageService(Optional.of("Bienvenue %username%."));
        ManualScheduledExecutor scheduler = new ManualScheduledExecutor();
        GuildMemberJoinListener joinListener = new GuildMemberJoinListener(botApiService, coordinatorWith(quickLeaveCatalogue(false)), messageService, false, new QuickLeaveTracker(scheduler));

        CapturedMessages capturedMessages = new CapturedMessages();
        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of("99", role("99", "Novice", Color.PINK)), Map.of("10", textChannel("10", capturedMessages)), capturedMessages, null);
        Member member = member("user-1", "Melaine", guild, List.of());

        joinListener.onGuildMemberJoin(new GuildMemberJoinEvent(jdaSelf(), 1L, member));

        assertThat(capturedMessages.sentEmbeds).hasSize(1);
        assertThat(scheduler.scheduledDelaysMillis()).isEmpty();
    }

    @Test
    void emojiListenerRefreshesOnAllSupportedEmojiEvents() {
        RecordingGuildEmojiRefreshDebouncer debouncer = new RecordingGuildEmojiRefreshDebouncer();
        GuildEmojiListener listener = new GuildEmojiListener(debouncer);

        Guild guild = guild("guild-1", "Gachamélia", "icon", Map.of(), Map.of(), new CapturedMessages(), null);
        RichCustomEmoji emoji = emoji("20", "comete", guild);

        listener.onEmojiAdded(new EmojiAddedEvent(jdaSelf(), 1L, emoji));
        listener.onEmojiRemoved(new EmojiRemovedEvent(jdaSelf(), 2L, emoji));
        listener.onEmojiUpdateName(new EmojiUpdateNameEvent(jdaSelf(), 3L, emoji, "ancienne"));
        listener.onEmojiUpdateRoles(new EmojiUpdateRolesEvent(jdaSelf(), 4L, emoji, List.of()));

        assertThat(debouncer.guildIds).containsExactly("guild-1", "guild-1", "guild-1", "guild-1");
    }

    private static CatalogueEnvelope sampleCatalogue(String welcomeChannelId, String byeChannelId, String staffRoleId) {
        return sampleCatalogue(welcomeChannelId, byeChannelId, staffRoleId, "Novice sortant");
    }

    private static CatalogueEnvelope sampleCatalogue(String welcomeChannelId, String byeChannelId, String staffRoleId, String byeTitle) {
        return sampleCatalogue(new ApiServerSettings(welcomeChannelId, byeChannelId, staffRoleId), byeTitle);
    }

    private static CatalogueEnvelope quickLeaveCatalogue(boolean enabled) {
        return sampleCatalogue(new ApiServerSettings("10", "11", "12", enabled, 7), "Novice sortant");
    }

    private static CatalogueEnvelope sampleCatalogue(ApiServerSettings settings, String byeTitle) {
        return new CatalogueEnvelope(
                new ApiDiscordServer("guild-1", "Gachamélia", "icon", settings),
                new ApiCatalogue(
                        List.of(new ApiRank(
                                1L,
                                "99",
                                "Novice",
                                100,
                                byeTitle,
                                false,
                                List.of(new ApiMessage(1L, "Bienvenue %username%.")),
                                List.of(new ApiMessage(2L, "A bientôt %username%."))
                        )),
                        List.of(new ApiRole(
                                2L,
                                "Comète",
                                100,
                                new ApiEmoji("server", null, "20", "comete", false, true, "<:comete:20>", null),
                                List.of(new ApiRoleStat(5L, "Force", 100))
                        )),
                        List.of(new ApiStat(5L, "Force")),
                        List.of(new ApiElement(3L, "Ambre", new ApiEmoji("unicode", "🌘", null, null, false, true, "🌘", null)))
                )
        );
    }

    private static CatalogueEnvelope unreadyCatalogue(String welcomeChannelId, String byeChannelId, String staffRoleId) {
        CatalogueEnvelope readyCatalogue = sampleCatalogue(welcomeChannelId, byeChannelId, staffRoleId);
        return new CatalogueEnvelope(
                readyCatalogue.server(),
                new ApiCatalogueValidation(false, List.of("role_catalogue_empty"), List.of()),
                readyCatalogue.catalogue()
        );
    }

    private static UserEnvelope sampleUserEnvelope() {
        return new UserEnvelope(new ApiUser(
                1L,
                "user-1",
                new ApiUser.ApiRankSummary(1L, "99", "Novice", false),
                new ApiUser.ApiRoleSummary(2L, "Comète"),
                List.of(new ApiUser.ApiElementSummary(3L, "Ambre")),
                List.of(new ApiUserStat(5L, "Force", 7))
        ));
    }

    private static RecordingGuildRuntimeCoordinator coordinatorWith(CatalogueEnvelope envelope) {
        return new RecordingGuildRuntimeCoordinator(Optional.ofNullable(envelope)
                .filter(candidate -> candidate.validation().ready()));
    }

    private static JDA jdaForCommandRegistration(List<Collection<? extends CommandData>> registeredCommands) {
        CommandListUpdateAction updateAction = proxy(
                CommandListUpdateAction.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "addCommands" -> {
                        registeredCommands.add((Collection<? extends CommandData>) args[0]);
                        yield proxy;
                    }
                    case "queue" -> null;
                    case "getJDA", "setCheck", "deadline", "timeout", "addCheck" -> proxy;
                    case "submit" -> CompletableFuture.completedFuture(List.of());
                    case "complete" -> List.of();
                    case "toString" -> "CommandListUpdateAction[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        return proxy(
                JDA.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "updateCommands" -> updateAction;
                    case "toString" -> "JDA[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private static JDA jdaSelf() {
        SelfUser selfUser = proxy(
                SelfUser.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAvatarUrl", "getEffectiveAvatarUrl" -> "https://cdn.test/self.png";
                    case "getId" -> "bot-1";
                    case "toString" -> "User[self]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );

        return proxy(
                JDA.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getSelfUser" -> selfUser;
                    case "toString" -> "JDA[self]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private static Guild guild(
            String id,
            String name,
            String iconId,
            Map<String, Role> roles,
            Map<String, TextChannel> channels,
            CapturedMessages capturedMessages,
            CommandListUpdateAction updateAction
    ) {
        return proxy(
                Guild.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "getName" -> name;
                    case "getIconId" -> iconId;
                    case "getGuildChannelById" -> null;
                    case "getIconUrl" -> iconId == null ? null : "https://cdn.test/icons/" + iconId + ".png";
                    case "getRoleById" -> roles.get(String.valueOf(args[0]));
                    case "getTextChannelById" -> channels.get(String.valueOf(args[0]));
                    case "addRoleToMember" -> auditableRestAction(() -> capturedMessages.roleAssignments.add(((Member) args[0]).getId() + "->" + ((Role) args[1]).getId()));
                    case "updateCommands" -> updateAction;
                    case "toString" -> "Guild[" + id + "]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );
    }

    private static Member member(String id, String effectiveName, Guild guild, List<Role> roles) {
        return member(id, effectiveName, guild, roles, false);
    }

    private static Member member(String id, String effectiveName, Guild guild, List<Role> roles, boolean bot) {
        User user = proxy(
                User.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "getEffectiveName", "getName" -> effectiveName;
                    case "isBot" -> bot;
                    case "getAsTag" -> effectiveName + "#0001";
                    case "getAsMention" -> "<@" + id + ">";
                    case "getEffectiveAvatarUrl", "getAvatarUrl" -> "https://cdn.test/" + id + ".png";
                    case "toString" -> "User[" + id + "]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );

        return proxy(
                Member.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "getGuild" -> guild;
                    case "getUser" -> user;
                    case "getEffectiveName" -> effectiveName;
                    case "getRoles" -> roles;
                    case "getAsMention" -> "<@" + id + ">";
                    case "getTimeJoined" -> MEMBER_JOINED_AT.atOffset(ZoneOffset.UTC);
                    case "hasTimeJoined" -> true;
                    case "getJDA" -> jdaSelf();
                    case "toString" -> "Member[" + id + "]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );
    }

    private static Role role(String id, String name, Color color) {
        RoleColors colors = new RoleColors(color.getRGB(), 0, 0);
        return proxy(
                Role.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "getName" -> name;
                    case "getColors" -> colors;
                    case "toString" -> "Role[" + id + "]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );
    }

    private static TextChannel textChannel(String id, CapturedMessages capturedMessages) {
        return proxy(
                TextChannel.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "sendMessageEmbeds" -> {
                        if (args[0] instanceof Collection<?> embeds) {
                            for (Object embed : embeds) {
                                capturedMessages.sentEmbeds.add((MessageEmbed) embed);
                            }
                        } else if (args[0] instanceof MessageEmbed embed) {
                            capturedMessages.sentEmbeds.add(embed);
                        }
                        yield messageCreateAction();
                    }
                    case "toString" -> "TextChannel[" + id + "]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );
    }

    private static SlashCommandInteractionEvent slashCommandEvent(
            String name,
            Guild guild,
            Member member,
            Member optionMember,
            CapturedMessages capturedMessages
    ) {
        InteractionHook hook = proxy(
                InteractionHook.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "editOriginal" -> {
                        capturedMessages.editedOriginalMessages.add((String) args[0]);
                        yield webhookMessageEditAction();
                    }
                    case "setEphemeral" -> proxy;
                    case "getJDA" -> jdaSelf();
                    case "toString" -> "InteractionHook[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        MessageChannelUnion channel = proxy(
                MessageChannelUnion.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "sendMessageEmbeds" -> {
                        if (args[0] instanceof Collection<?> embeds) {
                            for (Object embed : embeds) {
                                capturedMessages.sentEmbeds.add((MessageEmbed) embed);
                            }
                        }
                        yield messageCreateAction();
                    }
                    case "sendMessageComponents" -> {
                        capturedMessages.sentContainers.add((Container) args[0]);
                        yield messageCreateAction();
                    }
                    case "asTextChannel" -> textChannel("10", capturedMessages);
                    case "toString" -> "MessageChannelUnion[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        net.dv8tion.jda.api.interactions.commands.SlashCommandInteraction interaction = proxy(
                net.dv8tion.jda.api.interactions.commands.SlashCommandInteraction.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> name;
                    case "getGuild" -> guild;
                    case "getMember" -> member;
                    case "getHook" -> hook;
                    case "getJDA" -> jdaSelf();
                    case "getChannel" -> channel;
                    case "getOptions" -> List.of();
                    case "toString" -> "SlashCommandInteraction[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        return new SlashCommandInteractionEvent(jdaSelf(), 1L, interaction);
    }


    private static RichCustomEmoji emoji(String id, String name, Guild guild) {
        return proxy(
                RichCustomEmoji.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "getName" -> name;
                    case "getGuild" -> guild;
                    case "getRoles" -> List.of();
                    case "toString" -> "Emoji[" + id + "]";
                    default -> defaultSnowflakeOrUnsupported(method.getName());
                }
        );
    }

    private static AuditableRestAction<Void> auditableRestAction(Runnable queueCallback) {
        return proxy(
                AuditableRestAction.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "queue" -> {
                        queueCallback.run();
                        yield null;
                    }
                    case "setCheck", "timeout", "deadline", "reason" -> proxy;
                    case "getJDA" -> jdaSelf();
                    case "submit" -> CompletableFuture.completedFuture(null);
                    case "complete" -> null;
                    case "toString" -> "AuditableRestAction[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private static <T> RestAction<T> restAction(T value) {
        return proxy(
                RestAction.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "queue" -> null;
                    case "setCheck", "timeout", "deadline", "addCheck" -> proxy;
                    case "getJDA" -> jdaSelf();
                    case "submit" -> CompletableFuture.completedFuture(value);
                    case "complete" -> value;
                    case "toString" -> "RestAction[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private static MessageCreateAction messageCreateAction() {
        return proxy(
                MessageCreateAction.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "queue" -> null;
                    case "setCheck", "timeout", "deadline", "addCheck", "useComponentsV2", "setAllowedMentions" -> proxy;
                    case "getJDA" -> jdaSelf();
                    case "submit" -> CompletableFuture.completedFuture(null);
                    case "complete" -> null;
                    case "toString" -> "MessageCreateAction[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private static WebhookMessageEditAction<?> webhookMessageEditAction() {
        return proxy(
                WebhookMessageEditAction.class,
                (proxy, method, args) -> switch (method.getName()) {
                    case "queue" -> null;
                    case "setCheck", "timeout", "deadline", "addCheck" -> proxy;
                    case "getJDA" -> jdaSelf();
                    case "submit" -> CompletableFuture.completedFuture(null);
                    case "complete" -> null;
                    case "toString" -> "WebhookMessageEditAction[test]";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class[]{type}, handler);
    }

    private static Object defaultSnowflakeOrUnsupported(String methodName) {
        return switch (methodName) {
            case "getIdLong" -> 1L;
            case "hashCode" -> 1;
            case "equals" -> false;
            case "compareTo" -> 0;
            default -> throw new UnsupportedOperationException(methodName);
        };
    }

    private static final class CapturedMessages {
        private final List<MessageEmbed> sentEmbeds = new ArrayList<>();
        private final List<Container> sentContainers = new ArrayList<>();
        private final List<String> editedOriginalMessages = new ArrayList<>();
        private final List<String> roleAssignments = new ArrayList<>();
    }

    private static final class RecordingBotApiService extends BotApiService {
        private final UserEnvelope envelope;
        private int ensureUserCalls;
        private int ensureStaffUserCalls;
        private String lastEnsureGuildId;
        private String lastEnsureUserId;
        private RuntimeException ensureUserFailure;
        private RuntimeException ensureStaffUserFailure;
        private ProgressionRecordsEnvelope records = new ProgressionRecordsEnvelope(null, null, null);
        private RuntimeException recordsFailure;
        private String lastRecordsGuildId;

        private RecordingBotApiService(UserEnvelope envelope) {
            super(null, null);
            this.envelope = envelope;
        }

        @Override
        public ProgressionRecordsEnvelope loadProgressionRecords(String guildId) {
            if (recordsFailure != null) {
                throw recordsFailure;
            }
            lastRecordsGuildId = guildId;
            return records;
        }

        @Override
        public String progressionRecordsPageUrl(String guildId) {
            return "https://example.test/gachamelia/app/serveurs/" + guildId + "/hauts-faits";
        }

        @Override
        public UserEnvelope ensureUser(String guildId, String userDiscordId) {
            if (ensureUserFailure != null) {
                throw ensureUserFailure;
            }
            ensureUserCalls++;
            lastEnsureGuildId = guildId;
            lastEnsureUserId = userDiscordId;
            return envelope;
        }

        @Override
        public UserEnvelope ensureStaffUser(String guildId, String userDiscordId) {
            if (ensureStaffUserFailure != null) {
                throw ensureStaffUserFailure;
            }
            ensureStaffUserCalls++;
            lastEnsureGuildId = guildId;
            lastEnsureUserId = userDiscordId;
            return envelope;
        }
    }

    private static final class RecordingGuildRuntimeCoordinator extends GuildRuntimeCoordinator {
        private Optional<CatalogueEnvelope> catalogue;
        private int executeRuntimeCalls;
        private boolean invalidateAfterRuntimeCall;

        private RecordingGuildRuntimeCoordinator(Optional<CatalogueEnvelope> catalogue) {
            super(
                    new RecordingBotApiService(sampleUserEnvelope()),
                    new GuildCatalogueCache(),
                    new RuntimeConfiguration(Duration.ofMinutes(5), 1, false),
                    ignored -> { }
            );
            this.catalogue = catalogue;
        }

        @Override
        public Optional<CatalogueEnvelope> findReadyCatalogue(String guildId) {
            return catalogue;
        }

        @Override
        public <T> T executeRuntime(Guild guild, Supplier<T> operation) {
            executeRuntimeCalls++;
            T result = operation.get();
            if (invalidateAfterRuntimeCall) {
                catalogue = Optional.empty();
            }
            return result;
        }

        private void invalidateAfterRuntimeCall() {
            invalidateAfterRuntimeCall = true;
        }
    }

    private static final class FixedCatalogueMessageService extends CatalogueMessageService {
        private final Optional<String> message;

        private FixedCatalogueMessageService(Optional<String> message) {
            super(new java.util.Random(0));
            this.message = message;
        }

        @Override
        public Optional<String> randomWelcomeMessage(CatalogueEnvelope envelope, long rankId) {
            return message;
        }

        @Override
        public Optional<String> randomByeMessage(CatalogueEnvelope envelope, long rankId) {
            return message;
        }
    }

    private static final class RecordingGuildEmojiRefreshDebouncer extends GuildEmojiRefreshDebouncer {
        private final List<String> guildIds = new ArrayList<>();

        private RecordingGuildEmojiRefreshDebouncer() {
            super(ignored -> { }, Duration.ZERO);
        }

        @Override
        public void requestRefresh(Guild guild) {
            guildIds.add(guild.getId());
        }
    }
}
