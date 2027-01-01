package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.inventory.ItemStack;
import ru.mcrealworld.jail.MCRWJailPlugin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class RewardContainerManager {

    private final MCRWJailPlugin plugin;

    public RewardContainerManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Сохраняет содержимое любого контейнера (бочка, сундук и др.) как шаблон для автовосполнения.
     */
    public boolean saveContainerTemplate(String name, Container container) {
        Location loc = container.getLocation();
        String base64 = plugin.getInventoryVaultManager().serializeItems(container.getInventory().getContents());
        String prefix = plugin.getDatabaseManager().getPrefix();
        String sql = """
            INSERT INTO %sreward_barrels (name, world, x, y, z, items_base64)
            VALUES (?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            world=VALUES(world), x=VALUES(x), y=VALUES(y), z=VALUES(z), items_base64=VALUES(items_base64)
        """.formatted(prefix);

        try (Connection conn = plugin.getDatabaseManager().getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.toLowerCase());
            ps.setString(2, loc.getWorld().getName());
            ps.setInt(3, loc.getBlockX());
            ps.setInt(4, loc.getBlockY());
            ps.setInt(5, loc.getBlockZ());
            ps.setString(6, base64);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка сохранения призового контейнера " + name + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * Восполняет все зарегистрированные призовые контейнеры (бочки, сундуки).
     */
    public int refillAllContainers() {
        String prefix = plugin.getDatabaseManager().getPrefix();
        String sql = "SELECT name, world, x, y, z, items_base64 FROM " + prefix + "reward_barrels";
        int restored = 0;

        try (Connection conn = plugin.getDatabaseManager().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String worldName = rs.getString("world");
                World world = Bukkit.getWorld(worldName);
                if (world == null) continue;

                int x = rs.getInt("x");
                int y = rs.getInt("y");
                int z = rs.getInt("z");
                String base64 = rs.getString("items_base64");
                ItemStack[] items = plugin.getInventoryVaultManager().deserializeItems(base64);

                Block block = world.getBlockAt(x, y, z);
                if (block.getState() instanceof Container container) {
                    container.getInventory().setContents(items);
                    container.update(true, false);
                    restored++;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка восполнения призовых контейнеров: " + e.getMessage());
        }
        return restored;
    }
}
