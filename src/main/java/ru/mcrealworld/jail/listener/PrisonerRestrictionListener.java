package ru.mcrealworld.jail.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.PrisonerData;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PrisonerRestrictionListener implements Listener {

    private final MCRWJailPlugin plugin;
    private final PlainTextComponentSerializer plainSerializer = PlainTextComponentSerializer.plainText();
    private final Map<UUID, Long> allowedTeleportUntil = new ConcurrentHashMap<>();

    public PrisonerRestrictionListener(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        plugin.getJailManager().handlePlayerJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        allowedTeleportUntil.remove(uuid);
        plugin.getJailManager().handlePlayerQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMoveActivity(PlayerMoveEvent event) {
        if (event.hasChangedBlock() || event.hasChangedOrientation()) {
            UUID uuid = event.getPlayer().getUniqueId();
            if (plugin.getJailManager().isJailed(uuid)) {
                plugin.getJailManager().recordActivity(uuid);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());

        if (data != null && !data.isEscaped()) {
            if (plugin.getConfig().getBoolean("restrictions.automatic-mute", true)) {
                event.setCancelled(true);
                plugin.getLangManager().send(player, "restrictions.muted");
            }
            return;
        }

        String plain = plainSerializer.serialize(event.message());
        boolean hideFromChat = plugin.getQuestChatManager().handleChatMessage(player, plain);
        if (hideFromChat) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("mcrwjail.bypass")) return;

        String raw = event.getMessage().trim().toLowerCase();
        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());

        // Для свободных игроков (и беглецов): проверяем разрешённые команды входа в тюрьму (/rg tp, /warp и т.д.)
        if (data == null || data.isEscaped()) {
            List<String> allowedTpCmds = plugin.getConfig().getStringList("restrictions.allowed-teleport-commands");
            for (String prefix : allowedTpCmds) {
                if (raw.startsWith(prefix.trim().toLowerCase())) {
                    allowedTeleportUntil.put(player.getUniqueId(), System.currentTimeMillis() + 2000L);
                    return;
                }
            }
            return;
        }

        // Для заключённых в камере: проверяем белый список разрешённых команд
        String baseCmd = raw.split("\\s+")[0];
        List<String> whitelist = plugin.getConfig().getStringList("restrictions.command-whitelist");
        for (String allowed : whitelist) {
            if (baseCmd.equalsIgnoreCase(allowed.trim())) {
                return;
            }
        }

        event.setCancelled(true);
        plugin.getLangManager().send(player, "restrictions.command-blocked");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("mcrwjail.bypass")) return;

        // Системные телепорты самого плагина (посадка в камеру, возврат при побеге) всегда пропускаем
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN
                || event.getCause() == PlayerTeleportEvent.TeleportCause.UNKNOWN) {
            return;
        }

        boolean fromInside = plugin.isInsidePrison(event.getFrom());
        boolean toInside = plugin.isInsidePrison(event.getTo());

        if (!fromInside && toInside && plugin.getConfig().getBoolean("restrictions.block-teleport-inside", true)) {
            long allowedUntil = allowedTeleportUntil.getOrDefault(player.getUniqueId(), 0L);
            if (System.currentTimeMillis() <= allowedUntil) {
                allowedTeleportUntil.remove(player.getUniqueId());
                return; // Разрешённый вход по /rg tp или /warp
            }
            event.setCancelled(true);
            plugin.getLangManager().send(player, "restrictions.teleport-blocked");
            return;
        }

        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data != null && !data.isEscaped() && fromInside && !toInside) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (plugin.isInsidePrison(player.getLocation())) {
            plugin.getJailManager().clearEssentialsBack(player);
        }

        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null) return;

        if (data.isEscaped()) {
            plugin.getEscapeGuardManager().handleEscapeeCaught(player, data);
        }
    }
}
