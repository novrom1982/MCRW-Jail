package ru.mcrealworld.jail.command;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.Map;

public class JailStatusCommand implements CommandExecutor {

    private final MCRWJailPlugin plugin;

    public JailStatusCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("jailsurrender")) {
            if (!(sender instanceof Player player)) return true;
            PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
            if (data == null || !data.isEscaped()) {
                plugin.getLangManager().send(player, "escape.not-escaped");
                return true;
            }
            plugin.getEscapeGuardManager().despawnGuardsFor(player.getUniqueId());
            data.setEscaped(false);
            data.setWavesCleared(0);
            data.setNextWaveTimestamp(0L);
            plugin.getDatabaseManager().savePrisoner(data);

            Location cellLoc = data.getCellId() > 0 && plugin.getCellManager().getCell(data.getCellId()) != null
                    ? plugin.getCellManager().getCell(data.getCellId()).toLocation()
                    : plugin.getCellManager().getSizoLocation(data.getPrisonName());
            if (cellLoc != null) {
                player.teleport(cellLoc);
            }
            plugin.getJailManager().runEventCommands("event-commands.on-jail", player.getName(), data.getReason(),
                    TimeParser.formatSeconds(data.getRemainingSeconds()));
            plugin.getLangManager().send(player, "escape.surrender-success");
            return true;
        }

        OfflinePlayer target;
        if (args.length > 0 && sender.hasPermission("mcrwjail.jail")) {
            target = Bukkit.getOfflinePlayerIfCached(args[0]);
            if (target == null) target = Bukkit.getOfflinePlayer(args[0]);
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            sender.sendMessage("Укажите игрока: /jailstatus <игрок>");
            return true;
        }

        String name = target.getName() != null ? target.getName() : args[0];
        PrisonerData data = plugin.getJailManager().getPrisoner(target.getUniqueId());
        if (data == null) {
            plugin.getLangManager().send(sender, "status.clean", Map.of("player", name));
            return true;
        }

        plugin.getLangManager().send(sender, "status.header", Map.of("player", name));
        if (data.isEscaped()) {
            long leftSec = Math.max(0L, (data.getNextWaveTimestamp() - System.currentTimeMillis()) / 1000L);
            int maxWaves = plugin.getConfig().getInt("escape-and-guards.waves-to-clear." + data.getType().name(), 3);
            String wavesStr = data.getWavesCleared() + "/" + (maxWaves < 0 ? "∞" : maxWaves);
            plugin.getLangManager().send(sender, "status.escaped", Map.of(
                    "waves", wavesStr,
                    "next_wave", TimeParser.formatSeconds(leftSec)
            ));
        } else {
            JailCell cell = data.getCellId() > 0 ? plugin.getCellManager().getCell(data.getCellId()) : null;
            String cellName = cell != null ? cell.getName() : "СИЗО";
            plugin.getLangManager().send(sender, "status.in-cell", Map.of(
                    "type", data.getType().name(),
                    "cell", cellName,
                    "time", TimeParser.formatSeconds(data.getRemainingSeconds()),
                    "reason", data.getReason()
            ));
        }
        return true;
    }
}
