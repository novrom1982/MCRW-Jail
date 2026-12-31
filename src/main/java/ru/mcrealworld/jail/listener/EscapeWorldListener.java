package ru.mcrealworld.jail.listener;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;

import java.util.HashSet;
import java.util.Set;

public class EscapeWorldListener implements Listener {

    private final MCRWJailPlugin plugin;

    public EscapeWorldListener(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Отслеживаем выход заключённого за пределы кубоида тюрьмы (тоннель в океан).
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPerimeterExit(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) return;

        Player player = event.getPlayer();
        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null || data.isEscaped()) return;

        String pName = data.getPrisonName();
        boolean wasInside = plugin.getPrisonManager().isInsidePrison(pName, event.getFrom());
        boolean nowInside = plugin.getPrisonManager().isInsidePrison(pName, event.getTo());

        if (wasInside && !nowInside) {
            if (data.getType() == JailType.SIZO) {
                var sizo = plugin.getCellManager().getSizoLocation(pName);
                if (sizo != null) player.teleport(sizo);
                return;
            }
            if (plugin.getConfig().getBoolean("escape-and-guards.enabled", true)) {
                plugin.getEscapeGuardManager().triggerEscape(player, data);
            }
        }
    }

    /**
     * Если заключённый умер внутри тюрьмы (например, в комнате мобов) — возрождаем его обратно в камеру.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrisonerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null || data.isEscaped()) return;

        JailCell cell = data.getCellId() > 0 ? plugin.getCellManager().getCell(data.getCellId()) : null;
        var loc = (cell != null && cell.toLocation() != null)
                ? cell.toLocation()
                : plugin.getCellManager().getSizoLocation(data.getPrisonName());
        if (loc != null) {
            event.setRespawnLocation(loc);
        }
    }

    /**
     * Разрешаем заключённым открывать люки, бочки, раздатчики, нажимать кнопки и плиты из белого списка,
     * но защищаем чужие сундуки-склады от вскрытия.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onPrisonInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("mcrwjail.bypass")) return;
        if (!plugin.isInsidePrison(player.getLocation())) return;

        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null) return;

        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        Material type = clicked.getType();
        Set<String> allowed = new HashSet<>(plugin.getConfig().getStringList("restrictions.allowed-interact-blocks"));

        if (event.getAction() == Action.PHYSICAL || allowed.contains(type.name())) {
            // Принудительно разрешаем использование разрешённых механизмов квеста (люки, плиты, раздатчики, бочки)
            event.setUseInteractedBlock(Event.Result.ALLOW);
        } else if (type == Material.CHEST || type == Material.TRAPPED_CHEST) {
            // Обычные и двойные сундуки складов в периметре тюрьмы закрыты для заключённых
            event.setCancelled(true);
        }
    }

    /**
     * Разрешаем заключённым выбрасывать предметы (нужно для активации нажимных плит и сортировщика ключей).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onPrisonDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (!plugin.isInsidePrison(player.getLocation())) return;

        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data != null && !data.isEscaped()) {
            event.setCancelled(false);
        }
    }
}

