package ru.mcrealworld.jail.api;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.PrisonerData;

import java.util.UUID;

public final class MCRWJailAPI {

    private MCRWJailAPI() {}

    public static boolean isJailed(UUID uuid) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        return plugin != null && plugin.getJailManager().isJailed(uuid);
    }

    public static boolean isEscaped(UUID uuid) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        if (plugin == null) return false;
        PrisonerData data = plugin.getJailManager().getPrisoner(uuid);
        return data != null && data.isEscaped();
    }

    public static JailType getJailType(UUID uuid) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        if (plugin == null) return null;
        PrisonerData data = plugin.getJailManager().getPrisoner(uuid);
        return data != null ? data.getType() : null;
    }

    public static long getRemainingSeconds(UUID uuid) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        if (plugin == null) return 0L;
        PrisonerData data = plugin.getJailManager().getPrisoner(uuid);
        return data != null ? data.getRemainingSeconds() : 0L;
    }

    /**
     * Посадить игрока в тюрьму через API (удобно для MCRW-Bank и других плагинов).
     */
    public static boolean jailPlayer(UUID uuid, long durationSeconds, String reason, String jailer, JailType type, boolean noPay) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        if (plugin == null) return false;
        OfflinePlayer target = Bukkit.getOfflinePlayer(uuid);
        String name = target.getName() != null ? target.getName() : uuid.toString();
        return plugin.getJailManager().jailPlayer(uuid, name, durationSeconds, reason, jailer, type, noPay, false);
    }

    /**
     * Полностью освободить игрока или снять розыск (например, при погашении кредита в MCRW-Bank).
     */
    public static boolean unjailPlayer(UUID uuid) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        return plugin != null && plugin.getJailManager().releasePlayer(uuid, true);
    }

    /**
     * Снять статус розыска беглецу без телепортации в тюрьму (возвращает конфискат и очищает суффикс).
     */
    public static boolean clearWanted(UUID uuid) {
        MCRWJailPlugin plugin = MCRWJailPlugin.getInstance();
        if (plugin == null) return false;
        PrisonerData data = plugin.getJailManager().getPrisoner(uuid);
        if (data == null || !data.isEscaped()) return false;
        return plugin.getJailManager().releasePlayer(uuid, false);
    }
}
