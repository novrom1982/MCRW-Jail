package ru.mcrealworld.jail.command;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.Prison;

import java.util.*;

public class JailAdminCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;
    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();

    public JailAdminCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mcrwjail.admin") && !sender.hasPermission("mcrwjail.create")) {
            plugin.getLangManager().send(sender, "admin.no-permission");
            return true;
        }
        if (args.length == 0) {
            plugin.getLangManager().send(sender, "admin.usage");
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "reload" -> {
                if (!checkPerm(sender, "mcrwjail.admin")) return true;
                plugin.reloadConfig();
                plugin.getLangManager().reload();
                plugin.getPrisonManager().reloadPrisons();
                plugin.getCellManager().reloadCells();
                plugin.getLangManager().send(sender, "admin.reloaded");
            }
            case "setreward" -> {
                if (!checkPerm(sender, "mcrwjail.admin")) return true;
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    plugin.getLangManager().send(sender, "admin.setreward-usage");
                    return true;
                }
                Block target = player.getTargetBlockExact(5);
                if (target == null || !(target.getState() instanceof Container container)) {
                    plugin.getLangManager().send(sender, "admin.not-a-container");
                    return true;
                }
                if (plugin.getRewardContainerManager().saveContainerTemplate(args[1], container)) {
                    plugin.getLangManager().send(sender, "admin.reward-saved", Map.of("name", args[1]));
                } else {
                    plugin.getLangManager().send(sender, "admin.reward-save-error");
                }
            }
            case "refillrewards" -> {
                if (!checkPerm(sender, "mcrwjail.admin")) return true;
                int count = plugin.getRewardContainerManager().refillAllContainers();
                plugin.getLangManager().send(sender, "admin.rewards-refilled", Map.of("count", String.valueOf(count)));
            }
            case "listprisons" -> {
                if (!checkPerm(sender, "mcrwjail.admin")) return true;
                plugin.getLangManager().send(sender, "admin.prisons-header");
                for (Prison p : plugin.getPrisonManager().getAllPrisons()) {
                    long cellsCount = plugin.getCellManager().getAllCells().stream()
                            .filter(c -> c.getPrisonName().equalsIgnoreCase(p.getName())).count();
                    plugin.getLangManager().send(sender, "admin.prisons-item", Map.of(
                            "name", p.getName(),
                            "world", p.getWorldName(),
                            "cells", String.valueOf(cellsCount)
                    ));
                }
            }
            case "pos1" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                pos1Map.put(player.getUniqueId(), player.getLocation());
                plugin.getLangManager().send(sender, "admin.pos1-set", Map.of("loc", formatBlockLoc(player.getLocation())));
            }
            case "pos2" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                pos2Map.put(player.getUniqueId(), player.getLocation());
                plugin.getLangManager().send(sender, "admin.pos2-set", Map.of("loc", formatBlockLoc(player.getLocation())));
            }
            case "createprison" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    plugin.getLangManager().send(sender, "admin.createprison-usage");
                    return true;
                }
                Location p1 = pos1Map.get(player.getUniqueId());
                Location p2 = pos2Map.get(player.getUniqueId());
                if (p1 == null || p2 == null || !p1.getWorld().equals(p2.getWorld())) {
                    plugin.getLangManager().send(sender, "admin.selection-missing");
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
                plugin.getLangManager().send(sender, "admin.prison-created", Map.of("name", pName));
            }
            case "addcell" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                if (args.length < 3) {
                    plugin.getLangManager().send(sender, "admin.addcell-usage");
                    return true;
                }
                String pName = args[1].toLowerCase();
                if (!plugin.getPrisonManager().exists(pName)) {
                    plugin.getLangManager().send(sender, "admin.prison-not-found", Map.of("name", pName));
                    return true;
                }
                String cellName = args[2];
                Location loc = player.getLocation();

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

                if (sx != null) {
                    plugin.getLangManager().send(sender, "admin.cell-added-with-sign", Map.of(
                            "cell", cellName, "prison", pName, "sign", sx + "," + sy + "," + sz
                    ));
                } else {
                    plugin.getLangManager().send(sender, "admin.cell-added", Map.of("cell", cellName, "prison", pName));
                }
            }
            case "setsizo" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                String pName = args.length >= 2 ? args[1].toLowerCase() : plugin.getPrisonManager().getDefaultPrisonName();
                Prison prison = plugin.getPrisonManager().getPrison(pName);
                if (prison == null) {
                    plugin.getLangManager().send(sender, "admin.prison-not-found", Map.of("name", pName));
                    return true;
                }
                prison.setSizoLocation(player.getLocation());
                plugin.getPrisonManager().registerOrUpdatePrison(prison);
                plugin.getLangManager().send(sender, "admin.sizo-set", Map.of("name", pName));
            }
            case "setrelease" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                String pName = args.length >= 2 ? args[1].toLowerCase() : plugin.getPrisonManager().getDefaultPrisonName();
                Prison prison = plugin.getPrisonManager().getPrison(pName);
                if (prison == null) {
                    plugin.getLangManager().send(sender, "admin.prison-not-found", Map.of("name", pName));
                    return true;
                }
                prison.setReleaseLocation(player.getLocation());
                plugin.getPrisonManager().registerOrUpdatePrison(prison);
                plugin.getLangManager().send(sender, "admin.release-set", Map.of("name", pName));
            }
            case "addsign" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    plugin.getLangManager().send(sender, "admin.addsign-usage");
                    return true;
                }
                JailCell cell = plugin.getCellManager().getCellByName(args[1]);
                if (cell == null) {
                    plugin.getLangManager().send(sender, "admin.cell-not-found", Map.of("cell", args[1]));
                    return true;
                }
                Block target = player.getTargetBlockExact(5);
                if (target == null || !(target.getState() instanceof Sign)) {
                    plugin.getLangManager().send(sender, "admin.not-a-sign");
                    return true;
                }
                cell.addSign(target.getX(), target.getY(), target.getZ());
                plugin.getDatabaseManager().saveCell(cell);
                plugin.getLangManager().send(sender, "admin.sign-added", Map.of(
                        "cell", cell.getName(),
                        "total", String.valueOf(cell.getSigns().size())
                ));
            }
            case "setchest" -> {
                if (!checkPerm(sender, "mcrwjail.create")) return true;
                if (!(sender instanceof Player player)) return true;
                if (args.length < 2) {
                    plugin.getLangManager().send(sender, "admin.setchest-usage");
                    return true;
                }
                JailCell cell = plugin.getCellManager().getCellByName(args[1]);
                if (cell == null) {
                    plugin.getLangManager().send(sender, "admin.cell-not-found", Map.of("cell", args[1]));
                    return true;
                }
                Block target = player.getTargetBlockExact(5);
                if (target == null || (target.getType() != org.bukkit.Material.CHEST && target.getType() != org.bukkit.Material.TRAPPED_CHEST)) {
                    plugin.getLangManager().send(sender, "admin.not-a-chest");
                    return true;
                }
                cell.setChest(target.getX(), target.getY(), target.getZ());
                plugin.getDatabaseManager().saveCell(cell);
                plugin.getLangManager().send(sender, "admin.chest-set", Map.of("cell", cell.getName()));
            }
            default -> plugin.getLangManager().send(sender, "admin.unknown-subcommand");
        }
        return true;
    }

    private boolean checkPerm(CommandSender sender, String perm) {
        if (sender.hasPermission(perm)) return true;
        plugin.getLangManager().send(sender, "admin.no-permission");
        return false;
    }

    private String formatBlockLoc(Location loc) {
        return loc.getWorld().getName() + " [" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + "]";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>();
            if (sender.hasPermission("mcrwjail.admin")) {
                subs.addAll(List.of("reload", "listprisons", "setreward", "refillrewards"));
            }
            if (sender.hasPermission("mcrwjail.create")) {
                subs.addAll(List.of("pos1", "pos2", "createprison", "addcell", "addsign", "setchest", "setsizo", "setrelease"));
            }
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("setreward")) {
                return List.of("witch", "skeleton", "zombie");
            }
            if (sub.equals("addcell") || sub.equals("setsizo") || sub.equals("setrelease")) {
                return plugin.getPrisonManager().getAllPrisons().stream()
                        .map(Prison::getName)
                        .filter(n -> n.startsWith(args[1].toLowerCase()))
                        .toList();
            }
            if (sub.equals("addsign") || sub.equals("setchest")) {
                return plugin.getCellManager().getAllCells().stream()
                        .map(JailCell::getName)
                        .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                        .toList();
            }
        }
        return List.of();
    }
}
