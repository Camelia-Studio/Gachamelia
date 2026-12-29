package org.camelia.studio.gachamelia.services;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.api.dto.ApiUser;
import org.camelia.studio.gachamelia.api.dto.CatalogueEnvelope;
import org.camelia.studio.gachamelia.api.dto.UserEnvelope;
import org.camelia.studio.gachamelia.utils.EmbedUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.util.Optional;

/** Accueil d'un membre : création de sa fiche, rôle de rang et message de bienvenue. */
public class WelcomeService {
    private static final Logger logger = LoggerFactory.getLogger(WelcomeService.class);

    public enum Result {
        SENT, NOT_READY, NO_CHANNEL, FAILED
    }

    private final BotApiService botApiService;
    private final GuildRuntimeCoordinator coordinator;
    private final CatalogueMessageService messageService;
    private final QuickLeaveTracker quickLeaveTracker;

    public WelcomeService(
            BotApiService botApiService,
            GuildRuntimeCoordinator coordinator,
            CatalogueMessageService messageService,
            QuickLeaveTracker quickLeaveTracker
    ) {
        this.botApiService = botApiService;
        this.coordinator = coordinator;
        this.messageService = messageService;
        this.quickLeaveTracker = quickLeaveTracker;
    }

    /**
     * @param delayForQuickLeaves applique le filtre des départs rapides du serveur, pour une arrivée en direct
     */
    public Result welcome(Member member, boolean delayForQuickLeaves) {
        Guild guild = member.getGuild();
        Optional<CatalogueEnvelope> readyCatalogue = coordinator.findReadyCatalogue(guild.getId());
        if (readyCatalogue.isEmpty()) {
            return Result.NOT_READY;
        }
        // Enregistrée avant l'appel API pour qu'un départ immédiat soit bien vu comme rapide.
        QuickLeaveTracker.Arrival arrival = !delayForQuickLeaves ? null : QuickLeaveTracker.delayFor(readyCatalogue.get())
                .map(delay -> quickLeaveTracker.recordArrival(guild.getId(), member.getId(), delay))
                .orElse(null);
        try {
            UserEnvelope envelope = coordinator.executeRuntime(
                    guild,
                    () -> botApiService.ensureUser(guild.getId(), member.getId())
            );
            if (envelope.user() == null || envelope.user().rank() == null || envelope.user().role() == null) {
                return Result.FAILED;
            }

            CatalogueEnvelope catalogue = coordinator.findReadyCatalogue(guild.getId())
                    .orElseThrow(() -> new GuildNotReadyException(guild.getId()));
            Role role = guild.getRoleById(envelope.user().rank().discordId());
            Color color = new Color(0, 0, 0);

            if (role != null) {
                guild.addRoleToMember(member, role).queue();
                Color roleColor = role.getColors().getPrimary();
                if (roleColor != null) {
                    color = roleColor;
                }
            }

            String welcomeChannelId = catalogue.server().settings() != null ? catalogue.server().settings().welcomeChannelId() : null;
            if (welcomeChannelId == null || welcomeChannelId.isBlank()) {
                return Result.NO_CHANNEL;
            }

            TextChannel channel = guild.getTextChannelById(welcomeChannelId);
            if (channel == null) {
                return Result.NO_CHANNEL;
            }

            StringBuilder description = new StringBuilder();
            ApiUser user = envelope.user();
            String welcomeMessage = messageService.randomWelcomeMessage(catalogue, user.rank().id()).orElse("");
            description.append("Bravo ! Vous venez d'invoquer ")
                    .append(member.getAsMention()).append(" !\n")
                    .append("Il s'agit d'un personnage de rareté ")
                    .append(user.rank().name()).append(" ! ");

            if (!welcomeMessage.isBlank()) {
                description.append(welcomeMessage.replace("%username%", "**" + member.getEffectiveName() + "**"));
            }

            description.append("\n\n")
                    .append("__Caractéristiques principales__ :\n")
                    .append("• Rôle « ").append(user.role().name()).append(" ».").append("\n")
                    .append("• Élément « ")
                    .append(user.elements().stream().map(ApiUser.ApiElementSummary::name).reduce((a, b) -> a + ", " + b).orElse("Ø"))
                    .append(" ».").append("\n");

            EmbedBuilder embedBuilder = EmbedUtils.createDefaultEmbed(member.getJDA())
                    .setTitle(member.getEffectiveName() + " vient d'être invoqué !")
                    .setDescription(description)
                    .setThumbnail(member.getUser().getEffectiveAvatarUrl())
                    .setTimestamp(member.getTimeJoined())
                    .setColor(color);
            MessageEmbed embed = embedBuilder.build();
            Runnable welcome = () -> channel.sendMessageEmbeds(embed).queue();
            if (arrival == null) {
                welcome.run();
            } else {
                arrival.deliverWelcome(welcome);
            }
            return Result.SENT;
        } catch (RuntimeException exception) {
            logger.warn(
                    "Impossible de traiter l'arrivee du membre {} sur le serveur {} ({})",
                    member.getId(),
                    guild.getId(),
                    guild.getName(),
                    exception
            );
            return Result.FAILED;
        }
    }
}
