package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class JailManager {

    private final MCRWJailPlugin plugin;
    private final Map<UUID, PrisonerData> prisoners = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastActivityTime = new ConcurrentHashMap<>();
    private BukkitTask tickerTask;

    public JailManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
        this.prisoners.putAll(plugin.getDatabaseManager().loadAllPrisoners());
        startTicker();
    }

    public boolean isJailed(UUID uuid) {
        return prisoners.containsKey(uuid);
    }

    public PrisonerData getPrisoner(UUID uuid) {
        return prisoners.get(uuid);
    }

    public Collection<PrisonerData> getAllPrisoners() {
        return Collections.unmodifiableCollection(prisoners.values());
    }

    public void recordActivity(UUID uuid) {
        lastActivityTime.put(uuid, System.currentTimeMillis());
    }

    public boolean jailPlayer(UUID uuid, String playerName, long durationSeconds, String reason,
                              String jailer, JailType type, boolean noPay, boolean wipeInventory) {
        return jailPlayer(uuid, playerName, durationSeconds, reason, jailer,
                plugin.getPrisonManager().getDefaultPrisonName(), type, noPay, wipeInventory);
    }

    public boolean jailPlayer(UUID uuid, String playerName, long durationSeconds, String reason,
                              String jailer, String prisonName, JailType type, boolean noPay, boolean wipeInventory) {
        if (isJailed(uuid)) return false;

        String pName = (prisonName == null || prisonName.isBlank())
                ? plugin.getPrisonManager().getDefaultPrisonName()
                : prisonName.toLowerCase();
        if (!plugin.getPrisonManager().exists(pName)) return false;

        int cellId = -1;
        Location targetLoc;

        if (type == JailType.SIZO) {
            targetLoc = plugin.getCellManager().getSizoLocation(pName);
        } else {
            Optional<JailCell> freeCell = plugin.getCellManager().allocateFreeCell(pName, uuid);
            if (freeCell.isPresent()) {
                cellId = freeCell.get().getId();
                targetLoc = freeCell.get().toLocation();
            } else {
                targetLoc = plugin.getCellManager().getSizoLocation(pName);
            }
        }

        boolean effectiveNoPay = noPay || type == JailType.BANK || type == JailType.QUEST;
        PrisonerData data = new PrisonerData(uuid, playerName, type, cellId, durationSeconds, reason, jailer, effectiveNoPay, wipeInventory);
        data.setPrisonName(pName);

        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            plugin.getInventoryVaultManager().confiscate(online, data);
            if (targetLoc != null) {
                online.teleport(targetLoc);
            }
            recordActivity(uuid);
            if (type == JailType.SIZO) {
                plugin.getLangManager().send(online, "jail.jailed-sizo", Map.of(
                        "time", TimeParser.formatSeconds(durationSeconds),
                        "reason", reason
                ));
            } else {
                plugin.getLangManager().send(online, "jail.jailed-target", Map.of(
                        "time", TimeParser.formatSeconds(durationSeconds),
                        "reason", reason
                ));
            }
        }

        prisoners.put(uuid, data);
        if (cellId > 0) {
            JailCell cell = plugin.getCellManager().getCell(cellId);
            plugin.getCellManager().updateCellSign(cell, data);
        }

        plugin.getDatabaseManager().savePrisoner(data);
        plugin.getDatabaseManager().insertRecord(uuid, playerName, jailer, reason, durationSeconds, type);

        String timeFormatted = TimeParser.formatSeconds(durationSeconds);
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            plugin.getLangManager().send(onlinePlayer, "jail.jailed-broadcast", Map.of(
                    "player", playerName,
                    "jailer", jailer,
                    "time", timeFormatted,
                    "reason", reason
            ));
        }

        runEventCommands("event-commands.on-jail", playerName, reason, TimeParser.formatSeconds(durationSeconds));
        return true;
    }

    public boolean releasePlayer(UUID uuid, boolean teleportToExit) {
        PrisonerData data = prisoners.remove(uuid);
        if (data == null) return false;

        lastActivityTime.remove(uuid);
        plugin.getEscapeGuardManager().despawnGuardsFor(uuid);

        if (data.getCellId() > 0) {
            plugin.getCellManager().releaseCell(data.getCellId());
        }

        boolean wasEscaped = data.isEscaped();
        plugin.getDatabaseManager().deletePrisoner(uuid);

        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            plugin.getInventoryVaultManager().restore(online, data);

            if (teleportToExit) {
                Location exit = null;
                if (plugin.getConfig().getBoolean("prison.return-to-previous-location", true)) {
                    exit = plugin.getInventoryVaultManager().deserializeLocation(data.getPreviousLocationSerialized());
                }
                if (exit == null) {
                    exit = plugin.getCellManager().getReleaseLocation(data.getPrisonName());
                }
                if (exit != null) {
                    online.teleport(exit);
                }
                clearEssentialsBack(online);
            }

            if (data.isWipeInventory()) {
                plugin.getLangManager().send(online, "jail.released-wiped");
            } else if (!wasEscaped) {
                plugin.getLangManager().send(online, "jail.released-target");
            }
        }

        if (wasEscaped && !teleportToExit) {
            runEventCommands("event-commands.on-wanted-clear", data.getPlayerName(), data.getReason(), "0 сек.");
        } else {
            runEventCommands("event-commands.on-release", data.getPlayerName(), data.getReason(), "0 сек.");
        }
        return true;
    }

    public boolean scheduleOfflineRelease(UUID uuid) {
        PrisonerData data = prisoners.get(uuid);
        if (data == null) return false;

        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            return releasePlayer(uuid, !data.isEscaped());
        }

        if (data.getCellId() > 0) {
            plugin.getCellManager().releaseCell(data.getCellId());
            data.setCellId(-1);
        }
        data.setRemainingSeconds(0L);
        data.setEscaped(false);
        plugin.getDatabaseManager().savePrisoner(data);
        return true;
    }

    public void handlePlayerJoin(Player player) {
        UUID uuid = player.getUniqueId();
        PrisonerData data = prisoners.get(uuid);
        if (data == null) return;

        if (data.getRemainingSeconds() == 0L && !data.isInfinite() && !data.isEscaped()) {
            releasePlayer(uuid, true);
            return;
        }

        data.setPlayerName(player.getName());
        recordActivity(uuid);

        if (data.getSavedInventoryBase64() == null && !data.isEscaped()) {
            plugin.getInventoryVaultManager().confiscate(player, data);
            Location cellLoc = data.getCellId() > 0 && plugin.getCellManager().getCell(data.getCellId()) != null
                    ? plugin.getCellManager().getCell(data.getCellId()).toLocation()
                    : plugin.getCellManager().getSizoLocation(data.getPrisonName());
            if (cellLoc != null) {
                player.teleport(cellLoc);
            }
            plugin.getDatabaseManager().savePrisoner(data);
        } else if (!data.isEscaped() && !plugin.getPrisonManager().isInsidePrison(data.getPrisonName(), player.getLocation())) {
            Location cellLoc = data.getCellId() > 0 && plugin.getCellManager().getCell(data.getCellId()) != null
                    ? plugin.getCellManager().getCell(data.getCellId()).toLocation()
                    : plugin.getCellManager().getSizoLocation(data.getPrisonName());
            if (cellLoc != null) {
                player.teleport(cellLoc);
            }
        }
    }

    public void handlePlayerQuit(Player player) {
        UUID uuid = player.getUniqueId();
        PrisonerData data = prisoners.get(uuid);
        if (data == null) return;
        plugin.getEscapeGuardManager().despawnGuardsFor(uuid);
        plugin.getDatabaseManager().savePrisoner(data);
    }

    public void clearEssentialsBack(Player player) {
        if (!plugin.getConfig().getBoolean("restrictions.clear-back-on-death-or-release", true)) return;
        if (Bukkit.getPluginManager().isPluginEnabled("Essentials")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "essentials:back " + player.getName() + " clear");
        }
    }

    public void runEventCommands(String configPath, String playerName, String reason, String timeFormatted) {
        List<String> cmds = plugin.getConfig().getStringList(configPath);
        for (String raw : cmds) {
            String cmd = raw.replace("%player%", playerName)
                    .replace("%reason%", reason != null ? reason : "")
                    .replace("%time%", timeFormatted != null ? timeFormatted : "");
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }
    }

    private void startTicker() {
        long maxAfkSec = TimeParser.parseToSeconds(plugin.getConfig().getString("timers.max-afk-time", "10m"));
        boolean countdownOffline = plugin.getConfig().getBoolean("timers.countdown-offline", false);
        boolean foodControl = plugin.getConfig().getBoolean("timers.food-control.enabled", true);
        int minFood = plugin.getConfig().getInt("timers.food-control.min-food", 10);
        int maxFood = plugin.getConfig().getInt("timers.food-control.max-food", 20);

        this.tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            List<UUID> toRelease = new ArrayList<>();

            for (PrisonerData data : prisoners.values()) {
                UUID uuid = data.getUuid();
                Player online = Bukkit.getPlayer(uuid);

                if (data.isEscaped()) {
                    plugin.getEscapeGuardManager().tickEscapee(data, online, now);
                    continue;
                }

                if (online == null || !online.isOnline()) {
                    if (countdownOffline && !data.isInfinite()) {
                        long next = data.getRemainingSeconds() - 1;
                        data.setRemainingSeconds(Math.max(0, next));
                        if (next <= 0) toRelease.add(uuid);
                    }
                    continue;
                }

                if (foodControl) {
                    if (online.getFoodLevel() < minFood) online.setFoodLevel(minFood);
                    if (online.getFoodLevel() > maxFood) online.setFoodLevel(maxFood);
                }

                long lastAct = lastActivityTime.getOrDefault(uuid, now);
                boolean isAfk = maxAfkSec > 0 && (now - lastAct) > (maxAfkSec * 1000L);

                if (!isAfk && !data.isInfinite()) {
                    long next = data.getRemainingSeconds() - 1;
                    data.setRemainingSeconds(Math.max(0, next));

                    if (next % 15 == 0 && data.getCellId() > 0) {
                        JailCell cell = plugin.getCellManager().getCell(data.getCellId());
                        plugin.getCellManager().updateCellSign(cell, data);
                    }
                    if (next <= 0) {
                        toRelease.add(uuid);
                    }
                }
            }

            for (UUID uuid : toRelease) {
                releasePlayer(uuid, true);
            }
        }, 20L, 20L);
    }

    public void shutdown() {
        if (tickerTask != null) tickerTask.cancel();
        for (PrisonerData data : prisoners.values()) {
            plugin.getDatabaseManager().savePrisoner(data);
        }
    }
}
