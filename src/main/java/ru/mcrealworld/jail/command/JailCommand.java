package ru.mcrealworld.jail.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.Prison;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.*;

public class JailCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;

    public JailCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mcrwjail.jail")) {
            sender.sendMessage("§cНет прав.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§eИспользование: §f/jail <игрок> -t <время> -r <причина> [-j <тюрьма>] [nopay] [wipe] [sizo]");
            sender.sendMessage("§7Или коротко: §f/jail <игрок> <время> <причина> [-j <тюрьма>] [nopay] [wipe] [sizo]");
            return true;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) {
            target = Bukkit.getOfflinePlayer(args[0]);
        }
        String targetName = target.getName() != null ? target.getName() : args[0];

        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null && onlineTarget.hasPermission("mcrwjail.bypass") && !sender.isOp()) {
            plugin.getLangManager().send(sender, "jail.bypass-protected");
            return true;
        }

        if (plugin.getJailManager().isJailed(target.getUniqueId())) {
            plugin.getLangManager().send(sender, "jail.already-jailed", Map.of("player", targetName));
            return true;
        }

        long durationSeconds = 0L;
        boolean noPay = false;
        boolean wipe = false;
        String prisonName = plugin.getPrisonManager().getDefaultPrisonName();
        JailType type = JailType.RULE;
        List<String> reasonTokens = new ArrayList<>();

        int i = 1;
        boolean readingReasonFlag = false;
        while (i < args.length) {
            String token = args[i];
            String lower = token.toLowerCase();

            if (lower.equals("-t") && i + 1 < args.length) {
                durationSeconds = TimeParser.parseToSeconds(args[i + 1]);
                readingReasonFlag = false;
                i += 2;
                continue;
            }
            if (lower.equals("-j") && i + 1 < args.length) {
                prisonName = args[i + 1].toLowerCase();
                readingReasonFlag = false;
                i += 2;
                continue;
            }
            if (lower.equals("-r")) {
                readingReasonFlag = true;
                i++;
                continue;
            }
            if (lower.equals("nopay") || lower.equals("-nopay")) {
                noPay = true;
                i++;
                continue;
            }
            if (lower.equals("wipe") || lower.equals("-wipe")) {
                wipe = true;
                i++;
                continue;
            }
            if (lower.equals("sizo") || lower.equals("-sizo")) {
                type = JailType.SIZO;
                i++;
                continue;
            }
            if (lower.equals("bank") || lower.equals("-bank")) {
                type = JailType.BANK;
                noPay = true;
                i++;
                continue;
            }

            if (!readingReasonFlag && durationSeconds == 0L) {
                long parsed = TimeParser.parseToSeconds(token);
                if (parsed != 0L) {
                    durationSeconds = parsed;
                    i++;
                    continue;
                }
            }

            reasonTokens.add(token);
            i++;
        }

        if (durationSeconds == 0L) {
            sender.sendMessage("§cУкажите корректное время заключения (например: 30m, 2h, 1d или inf).");
            return true;
        }

        if (!plugin.getPrisonManager().exists(prisonName)) {
            sender.sendMessage("§cТюрьма §e" + prisonName + " §cне найдена!");
            return true;
        }

        String reason = reasonTokens.isEmpty() ? "Нарушение правил сервера" : String.join(" ", reasonTokens);
        if (reason.toLowerCase().contains("кредит") && type == JailType.RULE) {
            type = JailType.BANK;
            noPay = true;
        }

        String jailerName = sender.getName();
        boolean ok = plugin.getJailManager().jailPlayer(
                target.getUniqueId(), targetName, durationSeconds, reason, jailerName, prisonName, type, noPay, wipe
        );

        if (ok) {
            String timeFormatted = TimeParser.formatSeconds(durationSeconds);
            for (Player online : Bukkit.getOnlinePlayers()) {
                plugin.getLangManager().send(online, "jail.jailed-broadcast", Map.of(
                        "player", targetName,
                        "time", timeFormatted,
                        "reason", reason
                ));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("mcrwjail.jail")) return List.of();
        if (args.length == 1) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                    .toList();
        }
        if (args.length == 2) {
            return List.of("15m", "30m", "60m", "2h", "6h", "12h", "1d", "inf", "-t");
        }
        String prev = args[args.length - 2].toLowerCase();
        String last = args[args.length - 1].toLowerCase();
        if (prev.equals("-j")) {
            return plugin.getPrisonManager().getAllPrisons().stream()
                    .map(Prison::getName)
                    .filter(n -> n.startsWith(last))
                    .toList();
        }

        List<String> suggestions = new ArrayList<>(plugin.getConfig().getStringList("rule-suggestions"));
        suggestions.addAll(List.of("nopay", "wipe", "sizo", "-r", "-j"));
        return suggestions.stream()
                .filter(s -> s.toLowerCase().startsWith(last))
                .toList();
    }
}
