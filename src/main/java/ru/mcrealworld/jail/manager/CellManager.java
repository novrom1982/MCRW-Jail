package ru.mcrealworld.jail.manager;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class CellManager {

    private final MCRWJailPlugin plugin;
    private final Map<Integer, JailCell> cellsById = new ConcurrentHashMap<>();
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();

    public CellManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
        reloadCells();
    }

    public void reloadCells() {
        cellsById.clear();
        for (JailCell cell : plugin.getDatabaseManager().loadAllCells()) {
            cellsById.put(cell.getId(), cell);
        }
        plugin.getLogger().info("Загружено тюремных камер: " + cellsById.size());
    }

    public JailCell getCell(int id) {
        return cellsById.get(id);
    }

    public Collection<JailCell> getAllCells() {
        return Collections.unmodifiableCollection(cellsById.values());
    }

    public Optional<JailCell> allocateFreeCell(String prisonName, UUID prisonerUuid) {
        String targetPrison = (prisonName == null || prisonName.isBlank()) ? "default" : prisonName.toLowerCase();
        List<JailCell> free = cellsById.values().stream()
                .filter(c -> !c.isOccupied() && c.getPrisonName().equalsIgnoreCase(targetPrison))
                .toList();
        if (free.isEmpty()) return Optional.empty();

        boolean random = plugin.getConfig().getBoolean("prison.random-cell", true);
        JailCell chosen = random
                ? free.get(ThreadLocalRandom.current().nextInt(free.size()))
                : free.getFirst();

        chosen.setOccupantUuid(prisonerUuid);
        plugin.getDatabaseManager().updateCellOccupant(chosen.getId(), prisonerUuid);
        return Optional.of(chosen);
    }

    public void releaseCell(int cellId) {
        JailCell cell = cellsById.get(cellId);
        if (cell == null) return;
        cell.setOccupantUuid(null);
        plugin.getDatabaseManager().updateCellOccupant(cellId, null);
        clearCellSign(cell);
    }

    public JailCell getCellByName(String name) {
        if (name == null) return null;
        for (JailCell c : cellsById.values()) {
            if (c.getName().equalsIgnoreCase(name)) return c;
        }
        return null;
    }

    public void updateCellSign(JailCell cell, PrisonerData data) {
        if (cell == null || !cell.hasSigns() || !plugin.getConfig().getBoolean("cell-sign.enabled", true)) return;
        List<Location> locs = cell.toSignLocations();
        if (locs.isEmpty()) return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            List<String> lines = plugin.getConfig().getStringList("cell-sign.lines");
            String timeStr = TimeParser.formatSeconds(data.getRemainingSeconds());

            for (Location loc : locs) {
                if (!(loc.getBlock().getState() instanceof Sign sign)) continue;
                SignSide front = sign.getSide(Side.FRONT);
                for (int i = 0; i < 4; i++) {
                    String raw = i < lines.size() ? lines.get(i) : "";
                    raw = raw.replace("%player%", data.getPlayerName())
                            .replace("%time%", timeStr)
                            .replace("%reason%", data.getReason())
                            .replace("%cell%", cell.getName());
                    front.line(i, legacy.deserialize(raw));
                }
                sign.update(true, false);
            }
        });
    }

    public void clearCellSign(JailCell cell) {
        if (cell == null || !cell.hasSigns()) return;
        List<Location> locs = cell.toSignLocations();
        if (locs.isEmpty()) return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Location loc : locs) {
                if (!(loc.getBlock().getState() instanceof Sign sign)) continue;
                SignSide front = sign.getSide(Side.FRONT);
                for (int i = 0; i < 4; i++) {
                    front.line(i, Component.empty());
                }
                sign.update(true, false);
            }
        });
    }

    public Location getSizoLocation(String prisonName) {
        var prison = plugin.getPrisonManager().getPrison(prisonName);
        return prison != null ? prison.getSizoLocation() : null;
    }

    public Location getReleaseLocation(String prisonName) {
        var prison = plugin.getPrisonManager().getPrison(prisonName);
        return prison != null ? prison.getReleaseLocation() : null;
    }

    private Location readLocationFromConfig(String path) {
        String worldName = plugin.getConfig().getString(path + ".world", "world");
        var world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        double x = plugin.getConfig().getDouble(path + ".x");
        double y = plugin.getConfig().getDouble(path + ".y");
        double z = plugin.getConfig().getDouble(path + ".z");
        float yaw = (float) plugin.getConfig().getDouble(path + ".yaw", 0.0);
        float pitch = (float) plugin.getConfig().getDouble(path + ".pitch", 0.0);
        return new Location(world, x, y, z, yaw, pitch);
    }
}
