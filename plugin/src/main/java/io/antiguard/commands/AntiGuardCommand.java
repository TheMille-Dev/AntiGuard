package io.antiguard.commands;

import io.antiguard.AntiGuardPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /antiguard admin commands. */
public final class AntiGuardCommand implements CommandExecutor, TabCompleter {

    private final AntiGuardPlugin plugin;

    public AntiGuardCommand(AntiGuardPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.configStore().reload();
                sender.sendMessage(color("&aAntiGuard config reloaded."));
            }
            case "info" -> {
                String url = plugin.configStore().apiUrl();
                sender.sendMessage(color("&bAntiGuard &7v" + plugin.getDescription().getVersion()));
                sender.sendMessage(color("&7Database: &f" + (plugin.database() != null
                        ? plugin.database().typeLabel() + " (tables: " + plugin.configStore().dbTablePrefix() + "*)"
                        : "N/A")));
                sender.sendMessage(color("&7Checks: &fFly, Speed, Reach, KillAura, AutoClick, NoSwing, NoFall, FastBreak"));
                sender.sendMessage(color("&7Web UI: &fhttp://" + plugin.configStore().webHost() + ":" + plugin.configStore().webPort()));
            }
            case "alerts" -> {
                boolean on = plugin.configStore().alertsEnabled();
                sender.sendMessage(color((on ? "&aalerts&7: " : "&calerts&7: ")
                        + (on ? "enabled" : "disabled (see config.yml)")));
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(color("&bAntiGuard &7commands:"));
        sender.sendMessage(color("&7 /antiguard info &8— show status"));
        sender.sendMessage(color("&7 /antiguard reload &8— reload config.yml"));
        sender.sendMessage(color("&7 /antiguard alerts &8— alert toggle status"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : new String[]{"info", "reload", "alerts"}) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        }
        return out;
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
