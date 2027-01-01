package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EscapeGuardManager {

    private final MCRWJailPlugin plugin;
    // UUID беглеца -> список UUID заспавненных мобов текущей волны
    private final Map<UUID, Set<UUID>> activeGuards = new ConcurrentHashMap<>();
    private final Map<UUID, Long> squadDespawnAt = new ConcurrentHashMap<>();

    public EscapeGuardManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Фиксирует побег, когда заключённый выбирается за периметр тюрьмы.
     */
    public void triggerEscape(Player player, PrisonerData data) {
        if (data.isEscaped()) return;
        if (data.getType() == JailType.SIZO) return; // из СИЗО побег невозможен

        data.setEscaped(true);
        data.setWavesCleared(0);
        long intervalSec = TimeParser.parseToSeconds(plugin.getConfig().getString("escape-and-guards.wave-interval", "60m"));
        if (intervalSec <= 0) intervalSec = 3600L;
        data.setNextWaveTimestamp(System.currentTimeMillis() + intervalSec * 1000L);

        plugin.getDatabaseManager().savePrisoner(data);

        // Восполняем наградные бочки в комнатах мобов для следующих беглецов
        if (plugin.getConfig().getBoolean("reward-containers.refill-on-escape", true)) {
            plugin.getRewardContainerManager().refillAllContainers();
        }

        plugin.getLangManager().send(player, "escape.escaped-target");
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.getUniqueId().equals(player.getUniqueId())) {
                plugin.getLangManager().send(online, "escape.escaped-broadcast", Map.of("player", player.getName()));
            }
        }

        plugin.getJailManager().runEventCommands("event-commands.on-escape", player.getName(), data.getReason(),
                TimeParser.formatSeconds(data.getRemainingSeconds()));
    }

    public void tickEscapee(PrisonerData data, Player online, long now) {
        if (online == null || !online.isOnline()) return;
        UUID uuid = data.getUuid();

        // Проверяем состояние текущего отряда охраны
        Set<UUID> guards = activeGuards.get(uuid);
        if (guards != null) {
            long despawnTime = squadDespawnAt.getOrDefault(uuid, 0L);
            if (despawnTime > 0 && now >= despawnTime) {
                despawnGuardsFor(uuid);
                scheduleNextWave(data, now);
                return;
            }

            double maxDist = plugin.getConfig().getDouble("escape-and-guards.guard-teleport-distance", 30.0);
            guards.removeIf(entityUuid -> {
                Entity ent = Bukkit.getEntity(entityUuid);
                if (ent == null || ent.isDead() || !ent.isValid()) return true;
                if (ent instanceof Mob mob) {
                    mob.setTarget(online);
                    if (maxDist > 0 && ent.getWorld().equals(online.getWorld())
                            && ent.getLocation().distanceSquared(online.getLocation()) > maxDist * maxDist) {
                        ent.teleport(online.getLocation().add(2, 0, 2));
                    }
                }
                return false;
            });

            // Если беглец перебил весь отряд!
            if (guards.isEmpty()) {
                activeGuards.remove(uuid);
                squadDespawnAt.remove(uuid);
                onWaveDefeated(online, data, now);
            }
            return;
        }

        // Проверяем, не пора ли спавнить следующую волну
        if (now >= data.getNextWaveTimestamp()) {
            List<String> disabledWorlds = plugin.getConfig().getStringList("escape-and-guards.disabled-worlds");
            if (disabledWorlds.contains(online.getWorld().getName())) {
                return; // ждём пока игрок выйдет из лобби/безопасного мира
            }
            spawnWave(online, data, now);
        }
    }

    private void spawnWave(Player player, PrisonerData data, long now) {
        int waveNum = data.getWavesCleared() + 1;
        ConfigurationSection wavesSec = plugin.getConfig().getConfigurationSection("escape-and-guards.waves");
        if (wavesSec == null) return;

        // Если волн больше 3 (например, для BANK), берём последнюю максимальную конфигурацию волны
        String key = wavesSec.contains(String.valueOf(waveNum)) ? String.valueOf(waveNum) : "3";
        List<Map<?, ?>> mobsList = wavesSec.getMapList(key);
        if (mobsList.isEmpty()) return;

        Set<UUID> beforeIds = new HashSet<>();
        for (Entity e : player.getNearbyEntities(20, 20, 20)) {
            beforeIds.add(e.getUniqueId());
        }

        String cmdTemplate = plugin.getConfig().getString("escape-and-guards.spawn-command", "nmobs spawn %profile% %player% %tier%");
        for (Map<?, ?> entry : mobsList) {
            String profile = String.valueOf(entry.get("profile"));
            String tier = entry.containsKey("tier") ? String.valueOf(entry.get("tier")) : "normal";
            int count = entry.containsKey("count") ? Integer.parseInt(String.valueOf(entry.get("count"))) : 1;

            for (int i = 0; i < count; i++) {
                String cmd = cmdTemplate.replace("%profile%", profile)
                                        .replace("%player%", player.getName())
                                        .replace("%tier%", tier);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            }
        }

        // Собираем заспавненных рядом мобов для отслеживания их гибели и телепортации
        Set<UUID> spawnedGuards = new HashSet<>();
        for (Entity e : player.getNearbyEntities(20, 20, 20)) {
            if (!beforeIds.contains(e.getUniqueId()) && e instanceof LivingEntity && !(e instanceof Player)) {
                spawnedGuards.add(e.getUniqueId());
                if (e instanceof Mob mob) {
                    mob.setTarget(player);
                }
            }
        }

        activeGuards.put(player.getUniqueId(), spawnedGuards);
        long lifetimeMin = plugin.getConfig().getLong("escape-and-guards.squad-lifetime-minutes", 15L);
        squadDespawnAt.put(player.getUniqueId(), now + lifetimeMin * 60_000L);

        plugin.getLangManager().send(player, "escape.wave-spawned", Map.of("wave", String.valueOf(waveNum)));
    }

    private void onWaveDefeated(Player player, PrisonerData data, long now) {
        int cleared = data.getWavesCleared() + 1;
        data.setWavesCleared(cleared);

        int needed = plugin.getConfig().getInt("escape-and-guards.waves-to-clear." + data.getType().name(), 3);
        if (needed > 0 && cleared >= needed) {
            plugin.getLangManager().send(player, "escape.wanted-cleared");
            plugin.getJailManager().releasePlayer(player.getUniqueId(), false);
        } else {
            String maxStr = needed < 0 ? "∞" : String.valueOf(needed);
            plugin.getLangManager().send(player, "escape.wave-cleared", Map.of(
                    "wave", String.valueOf(cleared),
                    "max", maxStr
            ));
            scheduleNextWave(data, now);
            plugin.getDatabaseManager().savePrisoner(data);
        }
    }

    private void scheduleNextWave(PrisonerData data, long now) {
        long intervalSec = TimeParser.parseToSeconds(plugin.getConfig().getString("escape-and-guards.wave-interval", "60m"));
        if (intervalSec <= 0) intervalSec = 3600L;
        data.setNextWaveTimestamp(now + intervalSec * 1000L);
    }

    /**
     * Вызывается при смерти беглеца: возвращает в камеру и добавляет штрафное время.
     */
    public void handleEscapeeCaught(Player player, PrisonerData data) {
        UUID uuid = player.getUniqueId();
        despawnGuardsFor(uuid);

        long penaltySec = TimeParser.parseToSeconds(plugin.getConfig().getString("escape-and-guards.caught-penalty", "15m"));
        data.setEscaped(false);
        data.setWavesCleared(0);
        data.setNextWaveTimestamp(0L);
        if (!data.isInfinite() && penaltySec > 0) {
            data.setRemainingSeconds(data.getRemainingSeconds() + penaltySec);
        }
        plugin.getDatabaseManager().savePrisoner(data);

        Location returnCell = data.getCellId() > 0 && plugin.getCellManager().getCell(data.getCellId()) != null
                ? plugin.getCellManager().getCell(data.getCellId()).toLocation()
                : plugin.getCellManager().getSizoLocation(data.getPrisonName());

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.getInventory().clear();
                if (returnCell != null) {
                    player.teleport(returnCell);
                }
                plugin.getJailManager().clearEssentialsBack(player);
                plugin.getLangManager().send(player, "escape.caught-by-guards", Map.of(
                        "penalty", TimeParser.formatSeconds(penaltySec)
                ));
                plugin.getJailManager().runEventCommands("event-commands.on-jail", player.getName(), data.getReason(),
                        TimeParser.formatSeconds(data.getRemainingSeconds()));
            }
        }, 2L);
    }

    public void despawnGuardsFor(UUID prisonerUuid) {
        Set<UUID> guards = activeGuards.remove(prisonerUuid);
        squadDespawnAt.remove(prisonerUuid);
        if (guards != null) {
            for (UUID id : guards) {
                Entity ent = Bukkit.getEntity(id);
                if (ent != null && !ent.isDead()) {
                    ent.remove();
                }
            }
        }
    }
}
