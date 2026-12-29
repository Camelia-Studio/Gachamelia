package org.camelia.studio.gachamelia.commands.personnage;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import org.camelia.studio.gachamelia.interfaces.ISlashCommand;
import org.camelia.studio.gachamelia.services.WelcomeService;

import java.util.List;

/** Rejoue l'accueil d'un membre arrivé pendant que le bot était éteint. */
public class BienvenueCommand implements ISlashCommand {
    private final WelcomeService welcomeService;

    public BienvenueCommand(WelcomeService welcomeService) {
        this.welcomeService = welcomeService;
    }

    @Override
    public String getName() {
        return "bienvenue";
    }

    @Override
    public String getDescription() {
        return "Déclenche à nouveau le message de bienvenue d'un membre";
    }

    @Override
    public List<OptionData> getOptions() {
        return List.of(new OptionData(OptionType.USER, "membre", "Le membre à accueillir", true));
    }

    @Override
    public DefaultMemberPermissions getDefaultPermissions() {
        return DefaultMemberPermissions.enabledFor(Permission.MANAGE_SERVER);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        OptionMapping option = event.getOption("membre");
        Member member = option == null ? null : option.getAsMember();
        if (event.getGuild() == null || member == null) {
            event.getHook().editOriginal("Ce membre n'est pas sur le serveur").queue();
            return;
        }
        if (member.getUser().isBot()) {
            event.getHook().editOriginal("Les bots ne sont pas accueillis").queue();
            return;
        }

        String answer = switch (welcomeService.welcome(member, false)) {
            case SENT -> "Message de bienvenue envoyé pour %s".formatted(member.getEffectiveName());
            case NOT_READY -> "Ce serveur n'est pas encore prêt pour Gachamélia.";
            case NO_CHANNEL -> "Aucun salon d'arrivée n'est disponible : vérifiez la configuration du serveur.";
            case FAILED -> "Le message de bienvenue n'a pas pu être envoyé";
        };
        event.getHook().editOriginal(answer).queue();
    }
}
