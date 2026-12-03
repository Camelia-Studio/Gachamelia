package org.camelia.studio.gachamelia.services;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.api.dto.ApiUser;
import org.camelia.studio.gachamelia.api.dto.ApiRank;
import org.camelia.studio.gachamelia.api.dto.ApiProgressionSettings;
import org.camelia.studio.gachamelia.api.dto.UserEnvelope;
import org.camelia.studio.gachamelia.api.dto.XpAwardEnvelope;
import org.camelia.studio.gachamelia.api.dto.XpAwardRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

public final class XpAwardService {
    private static final Logger logger = LoggerFactory.getLogger(XpAwardService.class);
    private final BotApiService botApiService;
    private final GuildRuntimeCoordinator coordinator;

    public XpAwardService(BotApiService botApiService, GuildRuntimeCoordinator coordinator) {
        this.botApiService = botApiService;
        this.coordinator = coordinator;
    }

    public Optional<ApiProgressionSettings> settings(String guildId) {
        return coordinator.findReadyCatalogue(guildId)
                .map(envelope -> envelope.catalogue().progression())
                .filter(ApiProgressionSettings::configured);
    }

    public boolean allowedChannel(String guildId, String source, String channelId) {
        return settings(guildId)
                .map(settings -> settings.allows(source, channelId))
                .orElse(false);
    }

    public void awardMessage(Guild guild, Member member, String channelId, int length, int channelMessageCount) {
        award(guild, member, request(member, "message", channelId, length, channelMessageCount));
    }

    public void awardVoice(Guild guild, Member member, String channelId) {
        award(guild, member, request(member, "voice", channelId, null, null));
    }

    static int donorTier(String roleName) {
        return switch (roleName.strip()) {
            case "Le Potionnier Amateur" -> 1;
            case "Le Pixel Artiste Philanthrope" -> 2;
            case "Le Joueur Engagé" -> 3;
            case "Le Gardien de la Sagesse" -> 4;
            default -> 0;
        };
    }

    private XpAwardRequest request(Member member, String source, String channelId, Integer length, Integer channelMessageCount) {
        int donorTier = member.getRoles().stream().mapToInt(role -> donorTier(role.getName())).max().orElse(0);
        return new XpAwardRequest(source, channelId, member.getTimeBoosted() != null, donorTier, length, channelMessageCount);
    }

    private void award(Guild guild, Member member, XpAwardRequest request) {
        if (member.getUser().isBot() || !allowedChannel(guild.getId(), request.source(), request.channelId())) {
            return;
        }
        try {
            coordinator.executeRuntime(guild, () -> {
                UserEnvelope ensured = botApiService.ensureUser(guild.getId(), member.getId());
                ApiUser before = ensured.user();
                if (before == null || before.rank() == null || before.rank().staff()) {
                    return null;
                }
                XpAwardEnvelope awarded = botApiService.awardXp(guild.getId(), member.getId(), request);
                ApiUser after = awarded.user();
                if (after == null || after.rank() == null) {
                    return null;
                }
                synchronizeRankRole(guild, member, after.rank().discordId());
                return null;
            });
        } catch (RuntimeException exception) {
            logger.warn("Impossible d'attribuer l'XP {} au membre {} du serveur {}", request.source(), member.getId(), guild.getId(), exception);
        }
    }

    private void synchronizeRankRole(Guild guild, Member member, String desiredDiscordRoleId) {
        Role desired = guild.getRoleById(desiredDiscordRoleId);
        if (desired == null) {
            return;
        }
        var envelope = coordinator.findReadyCatalogue(guild.getId()).orElse(null);
        if (envelope == null || envelope.catalogue().progression() == null) {
            return;
        }
        var progressionIds = envelope.catalogue().progression().rankIds();
        List<Role> removals = envelope.catalogue().ranks().stream()
                .filter(rank -> progressionIds.contains(rank.id()) && !rank.discordId().equals(desiredDiscordRoleId))
                .map(ApiRank::discordId)
                .map(guild::getRoleById)
                .filter(role -> role != null && member.getRoles().contains(role))
                .toList();
        if (!member.getRoles().contains(desired) || !removals.isEmpty()) {
            guild.modifyMemberRoles(member, List.of(desired), removals).queue(
                    ignored -> {},
                    exception -> logger.warn("Impossible de synchroniser le rang Discord du membre {} sur {}", member.getId(), guild.getId(), exception)
            );
        }
    }
}
