package ru.mcrealworld.jail.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.PrisonerData;

import java.util.List;
import java.util.Map;

public class UnjailForceCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;

    public UnjailForceCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mcrwjail.unjail")) {
            sender.sendMessage("§cНет прав.");
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage("§eИспользование: §f/unjailforce <игрок>");
            return true;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[0]);
        String targetName = target.getName() != null ? target.getName() : args[0];

        PrisonerData data = plugin.getJailManager().getPrisoner(target.getUniqueId());
        if (data == null) {
            plugin.getLangManager().send(sender, "jail.not-jailed", Map.of("player", targetName));
            return true;
        }

        plugin.getJailManager().releasePlayer(target.getUniqueId(), !data.isEscaped());
        sender.sendMessage("§aДанные заключённого §e" + targetName + " §aпринудительно удалены из базы, камера освобождена.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("mcrwjail.unjail") || args.length != 1) return List.of();
        return plugin.getJailManager().getAllPrisoners().stream()
                .map(PrisonerData::getPlayerName)
                .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                .toList();
    }
}
