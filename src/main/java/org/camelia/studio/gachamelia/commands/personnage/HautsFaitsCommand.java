package org.camelia.studio.gachamelia.commands.personnage;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import org.camelia.studio.gachamelia.api.BotApiService;
import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;
import org.camelia.studio.gachamelia.interfaces.ISlashCommand;
import org.camelia.studio.gachamelia.utils.Configuration;
import org.camelia.studio.gachamelia.utils.EmbedUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** Affiche le tableau des hauts-faits de progression du serveur (top 5 par catégorie). */
public class HautsFaitsCommand implements ISlashCommand {
    private static final Logger logger = LoggerFactory.getLogger(HautsFaitsCommand.class);
    private static final String[] MEDALS = {"🥇", "🥈", "🥉"};
    private static final int NAME_MAX_LENGTH = 32;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yy");

    record Category(String key, String label, boolean duration) {
    }

    static final List<Category> EXPERIENCE = List.of(
            new Category("total_xp", "XP totale", false),
            new Category("daily_average_xp", "XP moyenne par jour", false)
    );

    static final List<Category> PASSAGES = List.of(
            new Category("rank_1_to_2", "1★ → 2★", true),
            new Category("rank_2_to_3", "2★ → 3★", true),
            new Category("rank_3_to_4", "3★ → 4★", true),
            new Category("rank_4_to_5", "4★ → 5★", true),
            new Category("rank_5_to_constellation_1", "5★ → ✪1", true),
            new Category("constellation_1_to_2", "✪1 → ✪2", true),
            new Category("constellation_2_to_3", "✪2 → ✪3", true),
            new Category("constellation_3_to_4", "✪3 → ✪4", true),
            new Category("constellation_4_to_5", "✪4 → ✪5", true)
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
            String xpUnit = Configuration.getInstance().getDotenv().get("XP_EMOJI", "XP");

            EmbedBuilder embed = EmbedUtils.createDefaultEmbed(event.getJDA())
                    .setTitle("Hauts-faits de " + event.getGuild().getName(), botApiService.progressionRecordsPageUrl(guildId))
                    .setDescription("Les cinq meilleurs membres de chaque catégorie. Les passages les plus rapides se mesurent de l'obtention d'un palier à celle du suivant.")
                    .setThumbnail(event.getGuild().getIconUrl());
            for (Category category : EXPERIENCE) {
                embed.addField(category.label(), fieldValue(records.category(category.key()), category.duration(), xpUnit), true);
            }
            embed.addBlankField(true);
            for (Category category : PASSAGES) {
                embed.addField(category.label(), fieldValue(records.category(category.key()), category.duration(), xpUnit), true);
            }

            event.getChannel().sendMessageEmbeds(List.of(embed.build())).queue();
            event.getHook().editOriginal("Tableau des hauts-faits du serveur").queue();
        } catch (RuntimeException exception) {
            logger.error("Impossible de charger les hauts-faits du serveur {}", guildId, exception);
            event.getHook().editOriginal("Les hauts-faits n'ont pas pu être chargés").queue();
        }
    }

    /** Lignes du top 5 d'une catégorie : médaille ou position, pseudo, valeur et date. */
    static String fieldValue(List<ProgressionRecordsEnvelope.Entry> entries, boolean duration, String xpUnit) {
        if (entries.isEmpty()) {
            return "—";
        }
        StringBuilder value = new StringBuilder();
        for (ProgressionRecordsEnvelope.Entry entry : entries) {
            String position = entry.position() >= 1 && entry.position() <= MEDALS.length ? MEDALS[entry.position() - 1] : entry.position() + ".";
            String amount = duration ? duration(entry.value()) : number(entry.value()) + " " + xpUnit;
            if (!value.isEmpty()) {
                value.append('\n');
            }
            value.append(position).append(' ').append(player(entry)).append(" — ").append(amount);
            String date = date(entry.achievedAt());
            if (date != null) {
                value.append(" *(").append(date).append(")*");
            }
        }
        return value.toString();
    }

    /** Pseudo connu, sinon mention du membre (affichée sans notification dans un embed). */
    static String player(ProgressionRecordsEnvelope.Entry entry) {
        String name = entry.playerName() == null ? "" : entry.playerName().strip();
        if (name.isEmpty()) {
            return "<@" + entry.userDiscordId() + ">";
        }
        if (name.codePointCount(0, name.length()) > NAME_MAX_LENGTH) {
            name = name.substring(0, name.offsetByCodePoints(0, NAME_MAX_LENGTH - 1)) + "…";
        }
        return "**" + MarkdownSanitizer.escape(name) + "**";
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

    private static String date(String achievedAt) {
        if (achievedAt == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(achievedAt).format(DATE);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
