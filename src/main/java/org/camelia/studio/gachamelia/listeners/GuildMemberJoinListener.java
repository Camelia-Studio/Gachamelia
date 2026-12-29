package org.camelia.studio.gachamelia.listeners;

import jakarta.annotation.Nonnull;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.services.CatalogueMessageService;
import org.camelia.studio.gachamelia.services.GuildRuntimeCoordinator;
import org.camelia.studio.gachamelia.services.QuickLeaveTracker;
import org.camelia.studio.gachamelia.services.WelcomeService;


public class GuildMemberJoinListener extends ListenerAdapter {
    private final boolean syncBotMembers;
    private final WelcomeService welcomeService;

    public GuildMemberJoinListener(
            BotApiService botApiService,
            GuildRuntimeCoordinator coordinator,
            CatalogueMessageService messageService
    ) {
        this(botApiService, coordinator, messageService, false);
    }

    public GuildMemberJoinListener(
            BotApiService botApiService,
            GuildRuntimeCoordinator coordinator,
            CatalogueMessageService messageService,
            boolean syncBotMembers
    ) {
        this(botApiService, coordinator, messageService, syncBotMembers, new QuickLeaveTracker());
    }

    public GuildMemberJoinListener(
            BotApiService botApiService,
            GuildRuntimeCoordinator coordinator,
            CatalogueMessageService messageService,
            boolean syncBotMembers,
            QuickLeaveTracker quickLeaveTracker
    ) {
        this.syncBotMembers = syncBotMembers;
        this.welcomeService = new WelcomeService(botApiService, coordinator, messageService, quickLeaveTracker);
    }

    @Override
    public void onGuildMemberJoin(@Nonnull GuildMemberJoinEvent event) {
        Member member = event.getMember();
        if (!syncBotMembers && member.getUser().isBot()) {
            return;
        }
        welcomeService.welcome(member, true);
    }
}
