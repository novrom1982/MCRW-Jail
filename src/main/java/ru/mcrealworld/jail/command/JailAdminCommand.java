package ru.mcrealworld.jail.command;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;

import java.util.List;

public class JailAdminCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;

    public JailAdminCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mcrwjail.admin")) {
            sender.sendMessage("§cНет прав.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("§eПодкоманды: §freload, importlegacy, setbarrel <имя>, refillbarrels, setsizo, setrelease");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getLangManager().reload();
                plugin.getCellManager().reloadCells();
                sender.sendMessage("§aКонфигурация, языковые файлы и камеры MCRW-Jail перезагружены.");
            }
            case "importlegacy" -> {
                sender.sendMessage("§eЗапуск импорта из старой базы данных...");
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    String result = plugin.getLegacyImporter().importFromLegacy();
                    sender.sendMessage("§a" + result);
                });
            }
            case "setbarrel" -> {
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    sender.sendMessage("§eУкажите имя бочки: §f/jailadmin setbarrel <witch|skeleton|zombie>");
                    return true;
                }
                Block target = player.getTargetBlockExact(5);
                if (target == null || !(target.getState() instanceof Barrel barrel)) {
                    sender.sendMessage("§cПосмотрите на бочку (не далее 5 блоков) и повторите команду.");
                    return true;
                }
                if (plugin.getRewardBarrelManager().saveBarrelTemplate(args[1], barrel)) {
                    sender.sendMessage("§aШаблон наградной бочки §e" + args[1] + " §aсохранён!");
                } else {
                    sender.sendMessage("§cОшибка сохранения шаблона бочки.");
                }
            }
            case "refillbarrels" -> {
                int count = plugin.getRewardBarrelManager().refillAllBarrels();
                sender.sendMessage("§aВосполнено наградных бочек: §e" + count);
            }
            case "setsizo" -> {
                if (!(sender instanceof Player player)) return true;
                saveLocationToConfig("prison.sizo-location", player.getLocation());
                sender.sendMessage("§aТочка СИЗО обновлена по вашей текущей позиции.");
            }
            case "setrelease" -> {
                if (!(sender instanceof Player player)) return true;
                saveLocationToConfig("prison.release-location", player.getLocation());
                sender.sendMessage("§aТочка освобождения обновлена по вашей текущей позиции.");
            }
            default -> sender.sendMessage("§cНеизвестная подкоманда.");
        }
        return true;
    }

    private void saveLocationToConfig(String path, Location loc) {
        plugin.getConfig().set(path + ".world", loc.getWorld().getName());
        plugin.getConfig().set(path + ".x", loc.getX());
        plugin.getConfig().set(path + ".y", loc.getY());
        plugin.getConfig().set(path + ".z", loc.getZ());
        plugin.getConfig().set(path + ".yaw", (double) loc.getYaw());
        plugin.getConfig().set(path + ".pitch", (double) loc.getPitch());
        plugin.saveConfig();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("mcrwjail.admin")) return List.of();
        if (args.length == 1) {
            return List.of("reload", "importlegacy", "setbarrel", "refillbarrels", "setsizo", "setrelease").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("setbarrel")) {
            return List.of("witch", "skeleton", "zombie");
        }
        return List.of();
    }
}
