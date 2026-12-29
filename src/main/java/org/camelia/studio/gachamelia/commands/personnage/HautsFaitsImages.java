package org.camelia.studio.gachamelia.commands.personnage;

import org.camelia.studio.gachamelia.api.dto.ProgressionRecordsEnvelope;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Dessine les tableaux des hauts-faits : Discord n'en propose pas dans ses messages.
 * Une image par section, pour qu'aucune ne soit trop haute à l'affichage.
 */
final class HautsFaitsImages {
    /** Une section : son image et le texte de remplacement lu par les lecteurs d'écran. */
    record Table(String fileName, String description, byte[] png) {
    }

    static final int WIDTH = 800;
    /** Au-delà, Discord rétrécit l'image au lieu de lui donner toute la largeur. */
    static final int MAX_HEIGHT = 480;
    private static final int TITLE_HEIGHT = 56;
    private static final int MARGIN = 20;
    /** Les premiers passages de la liste vont d'un rang à l'autre, les suivants sont des constellations. */
    private static final int RANK_PASSAGES = 4;
    private static final int PASSAGE_HEADER_HEIGHT = 46;
    private static final int PASSAGE_ROW_HEIGHT = 70;
    private static final Color BACKGROUND = new Color(0x23233a);
    private static final Color CARD = new Color(0x2c2c48);
    private static final Color LINE = new Color(0x3d3d60);
    private static final Color TEXT = new Color(0xeeeefc);
    private static final Color DIM = new Color(0x9d9dc0);
    private static final Color ACCENT = new Color(0xf08fb4);
    private static final Color[] MEDALS = {new Color(0xf2b632), new Color(0xc3cad6), new Color(0xd98a52)};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yy");

    private enum Align { LEFT, CENTER, RIGHT }

    private HautsFaitsImages() {
    }

    /** @param channelName nom affichable d'un salon à partir de son identifiant, null s'il est masqué */
    static List<Table> render(ProgressionRecordsEnvelope records, Function<String, String> channelName) {
        List<Table> tables = new ArrayList<>();
        ProgressionRecordsEnvelope.Stats stats = records.stats();
        if (stats != null) {
            tables.add(activity(stats));
        }
        tables.add(totals(records.category("total_xp")));
        if (stats != null && !stats.channels().isEmpty()) {
            tables.add(channels(stats.channels(), channelName));
        }
        // Deux images : réunis, les neuf paliers donnent une image haute que Discord réduit.
        tables.add(passages(records, "paliers.png", "Passages de palier",
                HautsFaitsCommand.PASSAGES.subList(0, RANK_PASSAGES)));
        tables.add(passages(records, "constellations.png", "Passages de constellation",
                HautsFaitsCommand.PASSAGES.subList(RANK_PASSAGES, HautsFaitsCommand.PASSAGES.size())));
        return tables;
    }

    private static Table activity(ProgressionRecordsEnvelope.Stats stats) {
        String[] labels = {"Membres actifs", "XP par jour et par membre", "XP par jour, tout le serveur"};
        ProgressionRecordsEnvelope.Periods[] values = {stats.activeMembers(), stats.memberDailyXp(), stats.serverDailyXp()};
        StringBuilder description = new StringBuilder("Activité, sur 30 jours puis depuis le début.");
        for (int index = 0; index < labels.length; index++) {
            description.append(' ').append(labels[index]).append(" : ").append(period(values[index], true))
                    .append(", ").append(period(values[index], false)).append('.');
        }
        return table("activite.png", "Activité", 50 + 50 * labels.length + 4, description.toString(), g -> {
            int top = TITLE_HEIGHT;
            text(g, "30 jours", 530, top + 34, 22, true, ACCENT, Align.RIGHT);
            text(g, "Depuis le début", 750, top + 34, 22, true, ACCENT, Align.RIGHT);
            for (int index = 0; index < labels.length; index++) {
                int row = top + 50 + index * 50;
                rule(g, row);
                text(g, labels[index], 40, row + 34, 25, false, TEXT, Align.LEFT);
                text(g, period(values[index], true), 530, row + 34, 28, true, TEXT, Align.RIGHT);
                text(g, period(values[index], false), 750, row + 34, 28, true, TEXT, Align.RIGHT);
            }
        });
    }

    private static String period(ProgressionRecordsEnvelope.Periods periods, boolean recent) {
        if (periods == null) {
            return "—";
        }
        return HautsFaitsCommand.number(recent ? periods.recent() : periods.allTime());
    }

    private static Table totals(List<ProgressionRecordsEnvelope.Entry> entries) {
        StringBuilder description = new StringBuilder("XP totale depuis le début.");
        for (ProgressionRecordsEnvelope.Entry entry : entries) {
            description.append(' ').append(entry.position()).append(". ").append(name(entry)).append(" : ")
                    .append(HautsFaitsCommand.number(entry.value())).append(" XP.");
        }
        List<Ranked> rows = entries.stream()
                .map(entry -> new Ranked(entry.position(), name(entry), entry.value()))
                .toList();
        return ranking("xp-totale.png", "XP totale depuis le début", description.toString(), rows);
    }

    private static Table channels(List<ProgressionRecordsEnvelope.Channel> channels,
                                  Function<String, String> channelName) {
        List<Ranked> rows = new ArrayList<>();
        StringBuilder description = new StringBuilder("Salons les plus généreux.");
        for (int index = 0; index < channels.size(); index++) {
            ProgressionRecordsEnvelope.Channel channel = channels.get(index);
            String visible = channelName.apply(channel.channelId());
            String name = visible == null ? null : "#" + visible;
            rows.add(new Ranked(index + 1, name, channel.xp()));
            description.append(' ').append(index + 1).append(". ").append(name == null ? "salon masqué" : name).append(" : ")
                    .append(HautsFaitsCommand.number(channel.xp())).append(" XP.");
        }
        return ranking("salons.png", "Salons les plus généreux", description.toString(), rows);
    }

    /** @param name null pour un nom à caviarder */
    private record Ranked(int position, String name, long xp) {
    }

    private static Table ranking(String fileName, String title, String description, List<Ranked> rows) {
        int height = Math.max(1, rows.size()) * 54 + 20;
        return table(fileName, title, height, description, g -> {
            if (rows.isEmpty()) {
                text(g, "Personne pour l'instant", 40, TITLE_HEIGHT + 46, 25, false, DIM, Align.LEFT);
                return;
            }
            for (int index = 0; index < rows.size(); index++) {
                Ranked ranked = rows.get(index);
                int row = TITLE_HEIGHT + 10 + index * 54;
                if (index > 0) {
                    rule(g, row);
                }
                medal(g, ranked.position(), 62, row + 27);
                if (ranked.name() == null) {
                    redaction(g, 100, row + 14, ranked.position());
                } else {
                    text(g, fit(g, ranked.name(), 27, 430), 100, row + 36, 27, false, TEXT, Align.LEFT);
                }
                text(g, HautsFaitsCommand.number(ranked.xp()) + " XP", 750, row + 36, 28, true, TEXT, Align.RIGHT);
            }
        });
    }

    /** Une ligne par palier : la première personne à l'avoir franchi, puis la plus rapide. */
    private static Table passages(ProgressionRecordsEnvelope records, String fileName, String title,
                                  List<HautsFaitsCommand.Passage> passages) {
        StringBuilder description = new StringBuilder(title).append('.');
        List<String> untouched = new ArrayList<>();
        for (HautsFaitsCommand.Passage passage : passages) {
            ProgressionRecordsEnvelope.Entry first = best(records, "first_" + passage.key());
            ProgressionRecordsEnvelope.Entry fastest = best(records, passage.key());
            if (first == null && fastest == null) {
                untouched.add(passage.label());
                continue;
            }
            description.append(' ').append(passage.label()).append(" :");
            if (first != null) {
                description.append(" premier ").append(name(first)).append(' ').append(date(first)).append(';');
            }
            if (fastest != null) {
                description.append(" plus rapide ").append(name(fastest)).append(" en ")
                        .append(HautsFaitsCommand.duration(fastest.value())).append('.');
            }
        }
        if (!untouched.isEmpty()) {
            description.append(" Pas encore réussis : ").append(String.join(", ", untouched)).append('.');
        }

        int height = PASSAGE_HEADER_HEIGHT + passages.size() * PASSAGE_ROW_HEIGHT + 8;
        return table(fileName, title, height, description.toString(), g -> {
            int top = TITLE_HEIGHT;
            text(g, "Palier", 40, top + 32, 26, true, ACCENT, Align.LEFT);
            text(g, "Premier", 230, top + 32, 26, true, ACCENT, Align.LEFT);
            text(g, "Le plus rapide", 510, top + 32, 26, true, ACCENT, Align.LEFT);
            for (int index = 0; index < passages.size(); index++) {
                HautsFaitsCommand.Passage passage = passages.get(index);
                ProgressionRecordsEnvelope.Entry first = best(records, "first_" + passage.key());
                ProgressionRecordsEnvelope.Entry fastest = best(records, passage.key());
                int row = top + PASSAGE_HEADER_HEIGHT + index * PASSAGE_ROW_HEIGHT;
                rule(g, row);
                text(g, passage.label(), 40, row + 46, 31, true,
                        first == null && fastest == null ? DIM : TEXT, Align.LEFT);
                holder(g, first, first == null ? null : date(first), 230, row);
                holder(g, fastest, fastest == null ? null : "en " + HautsFaitsCommand.duration(fastest.value()), 510, row);
            }
        });
    }

    private static void holder(Graphics2D g, ProgressionRecordsEnvelope.Entry entry, String detail, int x, int row) {
        if (entry == null) {
            text(g, "—", x, row + 46, 31, false, DIM, Align.LEFT);
            return;
        }
        text(g, fit(g, name(entry), 30, 250), x, row + 32, 30, false, TEXT, Align.LEFT);
        text(g, detail, x, row + 61, 23, false, DIM, Align.LEFT);
    }

    private static ProgressionRecordsEnvelope.Entry best(ProgressionRecordsEnvelope records, String category) {
        List<ProgressionRecordsEnvelope.Entry> entries = records.category(category);
        return entries.isEmpty() ? null : entries.get(0);
    }

    /** Pseudo connu, sinon les derniers chiffres de l'identifiant : une image n'affiche pas de mention. */
    static String name(ProgressionRecordsEnvelope.Entry entry) {
        String name = entry.playerName() == null ? "" : printable(entry.playerName());
        if (!name.isEmpty()) {
            return name;
        }
        String id = entry.userDiscordId();
        return "Membre " + id.substring(Math.max(0, id.length() - 4));
    }

    /** Retire les emojis et les caractères qu'aucune police installée ne sait dessiner. */
    static String printable(String value) {
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 24);
        StringBuilder kept = new StringBuilder();
        value.codePoints()
                .filter(codePoint -> {
                    int type = Character.getType(codePoint);
                    return type != Character.OTHER_SYMBOL && type != Character.MODIFIER_SYMBOL
                            && type != Character.FORMAT && type != Character.CONTROL
                            && !(codePoint >= 0xFE00 && codePoint <= 0xFE0F)
                            && font.canDisplay(codePoint);
                })
                .forEach(kept::appendCodePoint);
        return kept.toString().strip();
    }

    private static String date(ProgressionRecordsEnvelope.Entry entry) {
        if (entry.achievedAt() == null) {
            return "";
        }
        try {
            return OffsetDateTime.parse(entry.achievedAt()).format(DATE);
        } catch (DateTimeParseException exception) {
            return "";
        }
    }

    private static Table table(String fileName, String title, int cardHeight, String description,
                               Consumer<Graphics2D> content) {
        int height = TITLE_HEIGHT + cardHeight + MARGIN;
        BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(BACKGROUND);
            g.fillRect(0, 0, WIDTH, height);
            text(g, title, 28, 40, 30, true, TEXT, Align.LEFT);
            g.setColor(CARD);
            g.fillRoundRect(MARGIN, TITLE_HEIGHT, WIDTH - 2 * MARGIN, cardHeight, 22, 22);
            content.accept(g);
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", output);
            String alt = description.length() > 1024 ? description.substring(0, 1023) + "…" : description;
            return new Table(fileName, alt, output.toByteArray());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void text(Graphics2D g, String value, int x, int y, int size, boolean bold, Color color, Align align) {
        g.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        g.setColor(color);
        int width = g.getFontMetrics().stringWidth(value);
        g.drawString(value, switch (align) {
            case LEFT -> x;
            case CENTER -> x - width / 2;
            case RIGHT -> x - width;
        }, y);
    }

    /** Raccourcit un texte trop large pour sa colonne. */
    private static String fit(Graphics2D g, String value, int size, int maxWidth) {
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, size));
        if (g.getFontMetrics().stringWidth(value) <= maxWidth) {
            return value;
        }
        String shortened = value;
        while (!shortened.isEmpty() && g.getFontMetrics().stringWidth(shortened + "…") > maxWidth) {
            shortened = shortened.substring(0, shortened.offsetByCodePoints(shortened.length(), -1));
        }
        return shortened + "…";
    }

    /** Barre de caviardage : sa largeur dépend du rang seul, pour ne rien dire du nom. */
    private static void redaction(Graphics2D g, int x, int y, int position) {
        g.setColor(DIM);
        g.fillRoundRect(x, y, 210 - position % 3 * 30, 26, 8, 8);
    }

    private static void rule(Graphics2D g, int y) {
        g.setColor(LINE);
        g.fillRect(40, y, WIDTH - 80, 2);
    }

    private static void medal(Graphics2D g, int position, int x, int y) {
        if (position >= 1 && position <= MEDALS.length) {
            g.setColor(MEDALS[position - 1]);
            g.fillOval(x - 18, y - 18, 36, 36);
            text(g, Integer.toString(position), x, y + 8, 22, true, BACKGROUND, Align.CENTER);
        } else {
            text(g, Integer.toString(position), x, y + 8, 24, false, DIM, Align.CENTER);
        }
    }
}
