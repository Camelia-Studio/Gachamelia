package org.camelia.studio.gachamelia.services;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import org.camelia.studio.gachamelia.api.dto.ApiRank;
import org.camelia.studio.gachamelia.api.dto.CatalogueEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

/**
 * Donne au membre le rôle Discord de son rang actuel et retire les rôles des autres rangs du catalogue.
 */
public final class RankRoleSynchronizer {
    private static final Logger logger = LoggerFactory.getLogger(RankRoleSynchronizer.class);

    private RankRoleSynchronizer() {
    }

    public static void synchronize(Guild guild, Member member, String desiredRoleId, CatalogueEnvelope catalogue) {
        Role desired = desiredRoleId != null ? guild.getRoleById(desiredRoleId) : null;
        if (desired == null) {
            return;
        }
        List<Role> removals = staleRankRoles(guild, member, desiredRoleId, catalogue);
        if (removals.isEmpty()) {
            if (!member.getRoles().contains(desired)) {
                guild.addRoleToMember(member, desired).queue(
                        ignored -> { },
                        exception -> logFailure(guild, member, exception)
                );
            }
            return;
        }
        guild.modifyMemberRoles(member, List.of(desired), removals).queue(
                ignored -> { },
                exception -> logFailure(guild, member, exception)
        );
    }

    private static List<Role> staleRankRoles(Guild guild, Member member, String desiredRoleId, CatalogueEnvelope catalogue) {
        if (catalogue == null || catalogue.catalogue() == null || catalogue.catalogue().ranks() == null) {
            return List.of();
        }
        String staffRoleId = catalogue.server() != null && catalogue.server().settings() != null
                ? catalogue.server().settings().staffRoleId()
                : null;
        List<Role> memberRoles = member.getRoles();
        return catalogue.catalogue().ranks().stream()
                .map(ApiRank::discordId)
                .filter(Objects::nonNull)
                .filter(roleId -> !roleId.equals(desiredRoleId) && !roleId.equals(staffRoleId))
                .distinct()
                .map(guild::getRoleById)
                .filter(role -> role != null && memberRoles.contains(role))
                .toList();
    }

    private static void logFailure(Guild guild, Member member, Throwable exception) {
        logger.warn("Impossible de synchroniser le rang Discord du membre {} sur {}", member.getId(), guild.getId(), exception);
    }
}
