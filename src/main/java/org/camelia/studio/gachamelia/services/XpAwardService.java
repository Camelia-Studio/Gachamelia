package org.camelia.studio.gachamelia.services;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.api.dto.ApiUser;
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

    public void awardMessage(Guild guild, Member member, String channelId, int length, int channelMessageCount, boolean mentionPenalty) {
        award(guild, member, request(member, "message", channelId, length, channelMessageCount, mentionPenalty, null, null));
    }

    public void awardVoice(Guild guild, Member member, String channelId, boolean solo, boolean streaming) {
        award(guild, member, request(member, "voice", channelId, null, null, null, solo, streaming));
    }

    private XpAwardRequest request(Member member, String source, String channelId, Integer length, Integer channelMessageCount, Boolean mentionPenalty,
                                   Boolean solo, Boolean streaming) {
        List<String> roleIds = member.getRoles().stream().map(Role::getId).toList();
        return new XpAwardRequest(source, channelId, member.getTimeBoosted() != null, roleIds, length, channelMessageCount, mentionPenalty, displayName(member.getEffectiveName()), solo, streaming);
    }

    /** Pseudo conservé par l'API avec les hauts-faits ; null s'il est vide ou trop long. */
    static String displayName(String effectiveName) {
        String name = effectiveName == null ? "" : effectiveName.strip();
        return name.isEmpty() || name.codePointCount(0, name.length()) > 100 ? null : name;
    }

    private void award(Guild guild, Member member, XpAwardRequest request) {
        if (member.getUser().isBot() || !allowedChannel(guild.getId(), request.source(), request.channelId())) {
            return;
        }
        try {
            coordinator.executeRuntime(guild, () -> {
                UserEnvelope ensured = botApiService.ensureUser(guild.getId(), member.getId());
                ApiUser before = ensured.user();
                // Le rang staff gagne de l'XP s'il est l'un des paliers ; un rang hors paliers n'en gagne pas.
                if (before == null || before.rank() == null
                        || settings(guild.getId()).filter(settings -> settings.progresses(before.rank().id())).isEmpty()) {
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
        coordinator.findReadyCatalogue(guild.getId())
                .ifPresent(envelope -> RankRoleSynchronizer.synchronize(guild, member, desiredDiscordRoleId, envelope));
    }
}
