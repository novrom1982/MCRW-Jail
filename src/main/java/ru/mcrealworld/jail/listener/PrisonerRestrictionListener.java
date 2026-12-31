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
import java.util.UUID;

public class PrisonerRestrictionListener implements Listener {

    private final MCRWJailPlugin plugin;
    private final PlainTextComponentSerializer plainSerializer = PlainTextComponentSerializer.plainText();

    public PrisonerRestrictionListener(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        plugin.getJailManager().handlePlayerJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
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

        // Если игрок в тюрьме и не в бегах — применяем мут (если включён в конфиге)
        if (data != null && !data.isEscaped()) {
            if (plugin.getConfig().getBoolean("restrictions.automatic-mute", true)) {
                event.setCancelled(true);
                plugin.getLangManager().send(player, "restrictions.muted");
            }
            return;
        }

        // Проверка квестовой фразы "Хочу в тюрьму" для свободных игроков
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

        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null || data.isEscaped()) return; // беглецам команды не блокируем

        String raw = event.getMessage().trim().toLowerCase();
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

        boolean fromInside = plugin.isInsidePrison(event.getFrom());
        boolean toInside = plugin.isInsidePrison(event.getTo());

        // Закрываем дыру со складами: запрещаем телепортироваться внутрь периметра тюрьмы извне (в т.ч. /tp и /back)
        if (!fromInside && toInside && plugin.getConfig().getBoolean("restrictions.block-teleport-inside", true)) {
            event.setCancelled(true);
            plugin.getLangManager().send(player, "restrictions.teleport-blocked");
            return;
        }

        // Заключённому внутри камеры запрещаем любые телепорты за пределы тюрьмы (кроме наших плагиновых)
        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data != null && !data.isEscaped() && fromInside && !toInside) {
            if (event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN
                    && event.getCause() != PlayerTeleportEvent.TeleportCause.UNKNOWN) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        // Сбрасываем точку /back, если игрок погиб внутри тюрьмы (в т.ч. на складах или в лаве сортировщика)
        if (plugin.isInsidePrison(player.getLocation())) {
            plugin.getJailManager().clearEssentialsBack(player);
        }

        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null) return;

        if (data.isEscaped()) {
            // Если беглец погиб (от охраны или окружения) — возвращаем в камеру со штрафом
            plugin.getEscapeGuardManager().handleEscapeeCaught(player, data);
        }
    }
}

