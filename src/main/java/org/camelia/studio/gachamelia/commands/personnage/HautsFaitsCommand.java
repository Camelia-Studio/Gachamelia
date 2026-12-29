package org.camelia.studio.gachamelia.commands.personnage;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.container.ContainerChildComponent;
import net.dv8tion.jda.api.components.mediagallery.MediaGallery;
import net.dv8tion.jda.api.components.mediagallery.MediaGalleryItem;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.thumbnail.Thumbnail;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;
import org.camelia.studio.gachamelia.interfaces.ISlashCommand;
import org.camelia.studio.gachamelia.utils.EmbedUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Affiche le tableau des hauts-faits de progression et l'activité du serveur. */
public class HautsFaitsCommand implements ISlashCommand {
    private static final Logger logger = LoggerFactory.getLogger(HautsFaitsCommand.class);
    record Passage(String key, String label) {
    }

    static final List<Passage> PASSAGES = List.of(
            new Passage("rank_1_to_2", "1★ → 2★"),
            new Passage("rank_2_to_3", "2★ → 3★"),
            new Passage("rank_3_to_4", "3★ → 4★"),
            new Passage("rank_4_to_5", "4★ → 5★"),
            new Passage("rank_5_to_constellation_1", "5★ → ✪1"),
            new Passage("constellation_1_to_2", "✪1 → ✪2"),
            new Passage("constellation_2_to_3", "✪2 → ✪3"),
            new Passage("constellation_3_to_4", "✪3 → ✪4"),
            new Passage("constellation_4_to_5", "✪4 → ✪5")
    );

    private final BotApiService botApiService;

    public HautsFaitsCommand(BotApiService botApiService) {
        this.botApiService = botApiService;
    }

    @Override
    public String getName() {
        return "hautsfaits";
    }

    @Override
    public String getDescription() {
        return "Affiche le tableau des hauts-faits du serveur";
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            event.getHook().editOriginal("Le serveur n'a pas été trouvé").queue();
            return;
        }

        String guildId = event.getGuild().getId();
        try {
            ProgressionRecordsEnvelope records = botApiService.loadProgressionRecords(guildId);
            Container board = board(
                    event.getGuild().getName(),
                    event.getGuild().getIconUrl(),
                    botApiService.progressionRecordsPageUrl(guildId),
                    HautsFaitsImages.render(records,
                            id -> channelName(event.getGuild(), id, records.publicChannelRoleId())),
                    EmbedUtils.footerText()
            );

            event.getChannel().sendMessageComponents(board)
                    .useComponentsV2()
                    // Les mentions de secours ne doivent notifier personne.
                    .setAllowedMentions(Collections.emptyList())
                    .queue();
            event.getHook().editOriginal("Tableau des hauts-faits du serveur").queue();
        } catch (RuntimeException exception) {
            logger.error("Impossible de charger les hauts-faits du serveur {}", guildId, exception);
            event.getHook().editOriginal("Les hauts-faits n'ont pas pu être chargés").queue();
        }
    }

    static Container board(String guildName, String iconUrl, String pageUrl,
                           List<HautsFaitsImages.Table> tables, String footer) {
        TextDisplay header = TextDisplay.of("## Hauts-faits de " + MarkdownSanitizer.escape(guildName));
        List<ContainerChildComponent> children = new ArrayList<>();
        children.add(iconUrl == null ? header : Section.of(Thumbnail.fromUrl(iconUrl), header));
        for (HautsFaitsImages.Table table : tables) {
            children.add(MediaGallery.of(MediaGalleryItem
                    .fromFile(FileUpload.fromData(table.png(), table.fileName()))
                    .withDescription(table.description())));
        }
        children.add(ActionRow.of(Button.link(pageUrl, "Voir dans le backoffice")));
        children.add(TextDisplay.of("-# " + footer));
        return Container.of(children);
    }

    /** Nom affichable d'un salon public ; null s'il doit être masqué. */
    static String channelName(Guild guild, String channelId, String memberRoleId) {
        GuildChannel channel = guild.getGuildChannelById(channelId);
        // Un salon disparu ne peut plus prouver qu'il était public : il est masqué aussi.
        if (channel == null || !isPublic(guild, channel, memberRoleId)) {
            return null;
        }
        String name = HautsFaitsImages.printable(channel.getName());
        return name.isEmpty() ? "salon inconnu" : name;
    }

    private static boolean isPublic(Guild guild, GuildChannel channel, String memberRoleId) {
        if (channel.getType() == ChannelType.GUILD_PRIVATE_THREAD) {
            return false;
        }
        if (guild.getPublicRole().hasPermission(channel, Permission.VIEW_CHANNEL)) {
            return true;
        }
        Role memberRole = memberRoleId == null ? null : guild.getRoleById(memberRoleId);
        return memberRole != null && memberRole.hasPermission(channel, Permission.VIEW_CHANNEL);
    }

    /** Durée lisible, sur les deux unités les plus grandes : « 3 j 4 h », « 2 h 15 min », « 40 s ». */
    static String duration(long seconds) {
        long days = seconds / 86400;
        long hours = seconds % 86400 / 3600;
        long minutes = seconds % 3600 / 60;
        if (days > 0) {
            return days + " j" + (hours > 0 ? " " + hours + " h" : "");
        }
        if (hours > 0) {
            return hours + " h" + (minutes > 0 ? " " + minutes + " min" : "");
        }
        if (minutes > 0) {
            return minutes + " min";
        }
        return Math.max(0, seconds) + " s";
    }

    static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
