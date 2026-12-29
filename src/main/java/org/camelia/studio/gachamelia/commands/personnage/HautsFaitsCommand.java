package org.camelia.studio.gachamelia.commands.personnage;

import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.container.ContainerChildComponent;
import net.dv8tion.jda.api.components.section.Section;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.thumbnail.Thumbnail;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Affiche le tableau des hauts-faits de progression et l'activité du serveur. */
public class HautsFaitsCommand implements ISlashCommand {
    private static final Logger logger = LoggerFactory.getLogger(HautsFaitsCommand.class);
    private static final String[] MEDALS = {"🥇", "🥈", "🥉"};
    private static final int NAME_MAX_LENGTH = 32;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yy");

    /** Limite Discord du texte cumulé d'un message à components. */
    static final int TEXT_MAX_LENGTH = 4000;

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
            String xpUnit = Configuration.getInstance().getDotenv().get("XP_EMOJI", "XP");

            Container board = board(
                    records,
                    event.getGuild().getName(),
                    event.getGuild().getIconUrl(),
                    botApiService.progressionRecordsPageUrl(guildId),
                    xpUnit,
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

    static Container board(ProgressionRecordsEnvelope records, String guildName, String iconUrl, String pageUrl,
                           String xpUnit, String footer) {
        List<String> texts = texts(records, guildName, xpUnit, footer);
        TextDisplay header = TextDisplay.of(texts.get(0));
        List<ContainerChildComponent> children = new ArrayList<>();
        children.add(iconUrl == null ? header : Section.of(Thumbnail.fromUrl(iconUrl), header));
        for (String text : texts.subList(1, texts.size() - 1)) {
            children.add(Separator.createDivider(Separator.Spacing.SMALL));
            children.add(TextDisplay.of(text));
        }
        children.add(ActionRow.of(Button.link(pageUrl, "Voir dans le backoffice")));
        children.add(TextDisplay.of(texts.get(texts.size() - 1)));
        return Container.of(children);
    }

    /** Blocs de texte dans l'ordre d'affichage ; les pseudos raccourcissent tant que la limite est dépassée. */
    static List<String> texts(ProgressionRecordsEnvelope records, String guildName, String xpUnit, String footer) {
        List<String> texts;
        int nameLength = NAME_MAX_LENGTH;
        do {
            texts = new ArrayList<>();
            texts.add("## Hauts-faits de " + MarkdownSanitizer.escape(guildName));
            if (records.stats() != null) {
                texts.add(activity(records.stats(), xpUnit));
            }
            texts.add("### XP totale\n" + totals(records.category("total_xp"), xpUnit, nameLength));
            if (records.stats() != null && !records.stats().channels().isEmpty()) {
                texts.add(channels(records.stats().channels(), xpUnit));
            }
            texts.add(passages(records, nameLength));
            texts.add("-# " + footer);
            nameLength -= 4;
        } while (texts.stream().mapToInt(String::length).sum() > TEXT_MAX_LENGTH && nameLength >= 4);
        return texts;
    }

    private static String activity(ProgressionRecordsEnvelope.Stats stats, String xpUnit) {
        return "### Activité (30 derniers jours · depuis le début)\n"
                + "Membres actifs : " + periods(stats.activeMembers(), "") + "\n"
                + "Par jour et par membre actif : " + periods(stats.memberDailyXp(), " " + xpUnit) + "\n"
                + "Par jour sur le serveur : " + periods(stats.serverDailyXp(), " " + xpUnit);
    }

    private static String periods(ProgressionRecordsEnvelope.Periods periods, String unit) {
        if (periods == null) {
            return "—";
        }
        return "**" + number(periods.recent()) + "**" + unit + " · **" + number(periods.allTime()) + "**" + unit;
    }

    private static String channels(List<ProgressionRecordsEnvelope.Channel> channels, String xpUnit) {
        StringBuilder value = new StringBuilder("### Salons les plus généreux");
        for (int index = 0; index < channels.size(); index++) {
            ProgressionRecordsEnvelope.Channel channel = channels.get(index);
            value.append('\n').append(position(index + 1)).append(" <#").append(channel.channelId()).append("> — ")
                    .append(number(channel.xp())).append(' ').append(xpUnit);
        }
        return value.toString();
    }

    private static String totals(List<ProgressionRecordsEnvelope.Entry> entries, String xpUnit, int nameLength) {
        if (entries.isEmpty()) {
            return "—";
        }
        return entries.stream()
                .map(entry -> position(entry.position()) + " " + player(entry, nameLength) + " — "
                        + number(entry.value()) + " " + xpUnit + date(entry))
                .collect(Collectors.joining("\n"));
    }

    /** Pour chaque passage : la première personne à l'avoir réussi, puis les trois plus rapides. */
    private static String passages(ProgressionRecordsEnvelope records, int nameLength) {
        StringBuilder value = new StringBuilder("### Passages de palier");
        List<String> untouched = new ArrayList<>();
        for (Passage passage : PASSAGES) {
            List<ProgressionRecordsEnvelope.Entry> first = records.category("first_" + passage.key());
            List<ProgressionRecordsEnvelope.Entry> fastest = records.category(passage.key());
            if (first.isEmpty() && fastest.isEmpty()) {
                untouched.add(passage.label());
                continue;
            }
            value.append("\n**").append(passage.label()).append("**");
            if (!first.isEmpty()) {
                value.append(" — premier : ").append(player(first.get(0), nameLength)).append(date(first.get(0)));
            }
            if (!fastest.isEmpty()) {
                value.append('\n').append(fastest.stream()
                        .map(entry -> position(entry.position()) + " " + player(entry, nameLength) + " " + duration(entry.value()))
                        .collect(Collectors.joining(" · ")));
            }
        }
        if (!untouched.isEmpty()) {
            value.append("\n-# Pas encore réussis : ").append(String.join(", ", untouched));
        }
        return value.toString();
    }

    private static String position(int position) {
        return position >= 1 && position <= MEDALS.length ? MEDALS[position - 1] : position + ".";
    }

    private static String date(ProgressionRecordsEnvelope.Entry entry) {
        String date = date(entry.achievedAt());
        return date == null ? "" : " *(" + date + ")*";
    }

    /** Pseudo connu, sinon mention du membre (affichée sans notification dans un embed). */
    static String player(ProgressionRecordsEnvelope.Entry entry, int nameLength) {
        String name = entry.playerName() == null ? "" : entry.playerName().strip();
        if (name.isEmpty()) {
            return "<@" + entry.userDiscordId() + ">";
        }
        if (name.codePointCount(0, name.length()) > nameLength) {
            name = name.substring(0, name.offsetByCodePoints(0, nameLength - 1)) + "…";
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
