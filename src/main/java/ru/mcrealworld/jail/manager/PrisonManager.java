package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.Prison;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PrisonManager {

    private final MCRWJailPlugin plugin;
    private final Map<String, Prison> prisons = new ConcurrentHashMap<>();

    public PrisonManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
        reloadPrisons();
    }

    public void reloadPrisons() {
        prisons.clear();
        for (Prison p : plugin.getDatabaseManager().loadAllPrisons()) {
            prisons.put(p.getName().toLowerCase(), p);
        }

        // Если основной тюрьмы "default" ещё нет в БД — инициализируем её из config.yml
        if (!prisons.containsKey("default")) {
            String worldName = plugin.getConfig().getString("prison.world", "world");
            int minX = plugin.getConfig().getInt("prison.perimeter.min.x");
            int minY = plugin.getConfig().getInt("prison.perimeter.min.y");
            int minZ = plugin.getConfig().getInt("prison.perimeter.min.z");
            int maxX = plugin.getConfig().getInt("prison.perimeter.max.x");
            int maxY = plugin.getConfig().getInt("prison.perimeter.max.y");
            int maxZ = plugin.getConfig().getInt("prison.perimeter.max.z");

            Prison def = new Prison("default", worldName, minX, minY, minZ, maxX, maxY, maxZ);
            def.setReleaseLocation(readConfigLoc("prison.release-location"));
            def.setSizoLocation(readConfigLoc("prison.sizo-location"));

            prisons.put("default", def);
            plugin.getDatabaseManager().savePrison(def);
        }
        plugin.getLogger().info("Загружено тюрем: " + prisons.size());
    }

    public Prison getPrison(String name) {
        if (name == null || name.isBlank()) return prisons.get("default");
        return prisons.getOrDefault(name.toLowerCase(), prisons.get("default"));
    }

    public boolean exists(String name) {
        return name != null && prisons.containsKey(name.toLowerCase());
    }

    public Collection<Prison> getAllPrisons() {
        return Collections.unmodifiableCollection(prisons.values());
    }

    public void registerOrUpdatePrison(Prison prison) {
        prisons.put(prison.getName().toLowerCase(), prison);
        plugin.getDatabaseManager().savePrison(prison);
    }

    public boolean isInsideAnyPrison(Location loc) {
        if (loc == null) return false;
        for (Prison p : prisons.values()) {
            if (p.contains(loc)) return true;
        }
        return false;
    }

    public boolean isInsidePrison(String prisonName, Location loc) {
        Prison p = getPrison(prisonName);
        return p != null && p.contains(loc);
    }

    private Location readConfigLoc(String path) {
        String worldName = plugin.getConfig().getString(path + ".world", "world");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        double x = plugin.getConfig().getDouble(path + ".x");
        double y = plugin.getConfig().getDouble(path + ".y");
        double z = plugin.getConfig().getDouble(path + ".z");
        float yaw = (float) plugin.getConfig().getDouble(path + ".yaw", 0.0);
        float pitch = (float) plugin.getConfig().getDouble(path + ".pitch", 0.0);
        return new Location(world, x, y, z, yaw, pitch);
    }
}
