package me.dl.GravityGun;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.command.CommandSender;

import java.util.Collection;
import java.util.List;

final class PaperCommandsManager {
    PaperCommandsManager(GravityGun plugin, CommandsManager fallback) {
        BasicCommand command = new BasicCommand() {
            @Override
            public void execute(CommandSourceStack source, String[] args) {
                fallback.execute(source.getSender(), args);
            }

            @Override
            public Collection<String> suggest(CommandSourceStack source, String[] args) {
                return fallback.suggest(source.getSender(), args);
            }

            @Override
            public boolean canUse(CommandSender sender) {
                return true;
            }
        };
        plugin.registerCommand("gravity-gun", "Main GravityGun command", List.of("gg"), command);
    }
}
