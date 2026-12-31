package ru.mcrealworld.jail.command;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.Prison;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class JailAdminCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;
    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();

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
            sender.sendMessage("§eПодкоманды: §freload, importlegacy, setbarrel, refillbarrels, pos1, pos2, createprison, addcell, setsizo, setrelease, listprisons");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getLangManager().reload();
                plugin.getPrisonManager().reloadPrisons();
                plugin.getCellManager().reloadCells();
                sender.sendMessage("§aКонфигурация, языковые файлы, тюрьмы и камеры MCRW-Jail перезагружены.");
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
            case "pos1" -> {
                if (!(sender instanceof Player player)) return true;
                pos1Map.put(player.getUniqueId(), player.getLocation());
                sender.sendMessage("§aТочка §ePOS1 §aустановлена: §f" + formatBlockLoc(player.getLocation()));
            }
            case "pos2" -> {
                if (!(sender instanceof Player player)) return true;
                pos2Map.put(player.getUniqueId(), player.getLocation());
                sender.sendMessage("§aТочка §ePOS2 §aустановлена: §f" + formatBlockLoc(player.getLocation()));
            }
            case "createprison" -> {
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    sender.sendMessage("§eИспользование: §f/jailadmin createprison <название>");
                    return true;
                }
                Location p1 = pos1Map.get(player.getUniqueId());
                Location p2 = pos2Map.get(player.getUniqueId());
                if (p1 == null || p2 == null || !p1.getWorld().equals(p2.getWorld())) {
                    sender.sendMessage("§cСначала задайте обе точки периметра в одном мире: §e/jailadmin pos1 §cи §e/jailadmin pos2");
                    return true;
                }
                String pName = args[1].toLowerCase();
                Prison prison = new Prison(
                        pName,
                        p1.getWorld().getName(),
                        Math.min(p1.getBlockX(), p2.getBlockX()),
                        Math.min(p1.getBlockY(), p2.getBlockY()),
                        Math.min(p1.getBlockZ(), p2.getBlockZ()),
                        Math.max(p1.getBlockX(), p2.getBlockX()),
                        Math.max(p1.getBlockY(), p2.getBlockY()),
                        Math.max(p1.getBlockZ(), p2.getBlockZ())
                );
                plugin.getPrisonManager().registerOrUpdatePrison(prison);
                sender.sendMessage("§aТюрьма §e" + pName + " §aсоздана/обновлена! Теперь задайте точки §fsetsizo " + pName + "§a, §fsetrelease " + pName + " §aи камеры §faddcell " + pName + " <имя>§a.");
            }
            case "addcell" -> {
                if (!(sender instanceof Player player)) return true;
                if (args.length < 3) {
                    sender.sendMessage("§eИспользование: §f/jailadmin addcell <тюрьма> <имя_камеры>");
                    return true;
                }
                String pName = args[1].toLowerCase();
                if (!plugin.getPrisonManager().exists(pName)) {
                    sender.sendMessage("§cТюрьма §e" + pName + " §cне найдена.");
                    return true;
                }
                String cellName = args[2];
                Location loc = player.getLocation();

                // Авто-поиск таблички в радиусе 3 блоков от игрока для привязки к камере
                Integer sx = null, sy = null, sz = null;
                Block eyeTarget = player.getTargetBlockExact(5);
                if (eyeTarget != null && eyeTarget.getState() instanceof Sign) {
                    sx = eyeTarget.getX();
                    sy = eyeTarget.getY();
                    sz = eyeTarget.getZ();
                } else {
                    outer:
                    for (int dx = -3; dx <= 3; dx++) {
                        for (int dy = -1; dy <= 3; dy++) {
                            for (int dz = -3; dz <= 3; dz++) {
                                Block b = loc.getWorld().getBlockAt(loc.getBlockX() + dx, loc.getBlockY() + dy, loc.getBlockZ() + dz);
                                if (b.getState() instanceof Sign) {
                                    sx = b.getX();
                                    sy = b.getY();
                                    sz = b.getZ();
                                    break outer;
                                }
                            }
                        }
                    }
                }

                JailCell cell = new JailCell(0, cellName, loc.getWorld().getName(),
                        loc.getX(), loc.getY(), loc.getZ(), loc.getYaw(), loc.getPitch(), sx, sy, sz, null);
                cell.setPrisonName(pName);
                plugin.getDatabaseManager().saveCell(cell);
                plugin.getCellManager().reloadCells();

                String signInfo = (sx != null) ? " §7(табличка привязана: " + sx + "," + sy + "," + sz + ")" : " §7(без таблички)";
                sender.sendMessage("§aКамера §e" + cellName + " §aдобавлена в тюрьму §e" + pName + "§a!" + signInfo);
            }
            case "setsizo" -> {
                if (!(sender instanceof Player player)) return true;
                String pName = args.length >= 2 ? args[1].toLowerCase() : "default";
                Prison prison = plugin.getPrisonManager().getPrison(pName);
                if (prison == null) {
                    sender.sendMessage("§cТюрьма §e" + pName + " §cне найдена.");
                    return true;
                }
                prison.setSizoLocation(player.getLocation());
                plugin.getPrisonManager().registerOrUpdatePrison(prison);
                if (pName.equals("default")) {
                    saveLocationToConfig("prison.sizo-location", player.getLocation());
                }
                sender.sendMessage("§aТочка СИЗО для тюрьмы §e" + pName + " §aобновлена.");
            }
            case "setrelease" -> {
                if (!(sender instanceof Player player)) return true;
                String pName = args.length >= 2 ? args[1].toLowerCase() : "default";
                Prison prison = plugin.getPrisonManager().getPrison(pName);
                if (prison == null) {
                    sender.sendMessage("§cТюрьма §e" + pName + " §cне найдена.");
                    return true;
                }
                prison.setReleaseLocation(player.getLocation());
                plugin.getPrisonManager().registerOrUpdatePrison(prison);
                if (pName.equals("default")) {
                    saveLocationToConfig("prison.release-location", player.getLocation());
                }
                sender.sendMessage("§aТочка освобождения для тюрьмы §e" + pName + " §aобновлена.");
            }
            case "listprisons" -> {
                sender.sendMessage("§6=== Список тюрем ===");
                for (Prison p : plugin.getPrisonManager().getAllPrisons()) {
                    long cellsCount = plugin.getCellManager().getAllCells().stream()
                            .filter(c -> c.getPrisonName().equalsIgnoreCase(p.getName())).count();
                    sender.sendMessage("§e- " + p.getName() + " §7(мир: " + p.getWorldName() + ", камер: " + cellsCount + ")");
                }
            }
            default -> sender.sendMessage("§cНеизвестная подкоманда.");
        }
        return true;
    }

    private String formatBlockLoc(Location loc) {
        return loc.getWorld().getName() + " [" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + "]";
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
            return List.of("reload", "importlegacy", "setbarrel", "refillbarrels", "pos1", "pos2", "createprison", "addcell", "setsizo", "setrelease", "listprisons").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("setbarrel")) {
                return List.of("witch", "skeleton", "zombie");
            }
            if (sub.equals("addcell") || sub.equals("setsizo") || sub.equals("setrelease")) {
                return plugin.getPrisonManager().getAllPrisons().stream()
                        .map(Prison::getName)
                        .filter(n -> n.startsWith(args[1].toLowerCase()))
                        .toList();
            }
        }
        return List.of();
    }
}
