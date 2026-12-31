package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import ru.mcrealworld.jail.MCRWJailPlugin;

import java.sql.*;

public class RewardBarrelManager {

    private final MCRWJailPlugin plugin;

    public RewardBarrelManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Сохраняет текущее содержимое бочки, на которую смотрит админ, как эталон для автовосполнения.
     */
    public boolean saveBarrelTemplate(String name, Barrel barrel) {
        Location loc = barrel.getLocation();
        String base64 = plugin.getInventoryVaultManager().serializeItems(barrel.getInventory().getContents());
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
            plugin.getLogger().severe("Ошибка сохранения шаблона бочки " + name + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * Восполняет все зарегистрированные наградные бочки в комнатах мобов.
     */
    public int refillAllBarrels() {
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
                if (block.getState() instanceof Barrel barrel) {
                    barrel.getInventory().setContents(items);
                    barrel.update(true, false);
                    restored++;
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка восполнения наградных бочек: " + e.getMessage());
        }
        return restored;
    }
}
