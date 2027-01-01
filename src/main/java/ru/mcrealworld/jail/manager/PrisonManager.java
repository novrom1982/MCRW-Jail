package ru.mcrealworld.jail.manager;

import org.bukkit.Location;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.Prison;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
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
        if (prisons.isEmpty()) {
            plugin.getLogger().warning("Тюрьмы ещё не настроены! Используйте /jailadmin pos1, pos2 и createprison <имя>.");
        } else {
            plugin.getLogger().info("Загружено тюрем: " + prisons.size());
        }
    }

    public String getDefaultPrisonName() {
        return plugin.getConfig().getString("prison.default-prison", "default").toLowerCase();
    }

    public Prison getPrison(String name) {
        String key = (name == null || name.isBlank()) ? getDefaultPrisonName() : name.toLowerCase();
        return prisons.get(key);
    }

    public boolean exists(String name) {
        if (name == null || name.isBlank()) return prisons.containsKey(getDefaultPrisonName());
        return prisons.containsKey(name.toLowerCase());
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
}
