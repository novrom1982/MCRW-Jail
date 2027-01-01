package ru.mcrealworld.jail.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;

import java.util.Arrays;
import java.util.List;

public class JailVoteCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;

    public JailVoteCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игрокам.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("yes") || args[0].equalsIgnoreCase("да")) {
            if (!plugin.getVoteManager().isVoteActive()) {
                player.sendMessage("§eИспользование: §f/jailvote <игрок> [причина]");
                return true;
            }
            plugin.getVoteManager().castYesVote(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("no") || args[0].equalsIgnoreCase("нет")) {
            if (!plugin.getVoteManager().isVoteActive()) {
                player.sendMessage("§eСейчас нет активного голосования.");
                return true;
            }
            plugin.getVoteManager().castNoVote(player);
            return true;
        }

        if (!player.hasPermission("mcrwjail.vote.start")) {
            plugin.getLangManager().send(player, "admin.no-permission");
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage("§cИгрок не в сети.");
            return true;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage("§cНельзя запустить голосование против самого себя.");
            return true;
        }

        String reason = args.length > 1 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : null;
        plugin.getVoteManager().startVote(player, target, reason);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            if (plugin.getVoteManager().isVoteActive()) {
                return List.of("yes", "no");
            }
            if (!sender.hasPermission("mcrwjail.vote.start")) {
                return List.of();
            }
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
