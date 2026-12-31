package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.PrisonerData;

import java.util.Base64;
import java.util.Map;

public class InventoryVaultManager {

    private final MCRWJailPlugin plugin;

    public InventoryVaultManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    public void confiscate(Player player, PrisonerData data) {
        PlayerInventory inv = player.getInventory();

        data.setSavedInventoryBase64(serializeItems(inv.getStorageContents()));
        data.setSavedArmorBase64(serializeItems(inv.getArmorContents()));
        data.setSavedOffhandBase64(serializeItems(new ItemStack[]{inv.getItemInOffHand()}));
        data.setSavedExpLevel(player.getLevel());
        data.setSavedExpProgress(player.getExp());
        data.setPreviousLocationSerialized(serializeLocation(player.getLocation()));

        inv.clear();
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInOffHand(null);
        player.setLevel(0);
        player.setExp(0f);
        player.updateInventory();
    }

    public void restore(Player player, PrisonerData data) {
        if (data.isWipeInventory()) {
            data.setSavedInventoryBase64(null);
            data.setSavedArmorBase64(null);
            data.setSavedOffhandBase64(null);
            return;
        }

        PlayerInventory inv = player.getInventory();
        ItemStack[] storage = deserializeItems(data.getSavedInventoryBase64());
        ItemStack[] armor = deserializeItems(data.getSavedArmorBase64());
        ItemStack[] offhand = deserializeItems(data.getSavedOffhandBase64());

        // Если у игрока на руках остались вещи, добытые при побеге — добавляем их аккуратно, не затирая конфискат
        ItemStack[] currentItems = inv.getStorageContents();
        inv.clear();

        if (storage != null) {
            inv.setStorageContents(storage);
        }
        if (armor != null) {
            inv.setArmorContents(armor);
        }
        if (offhand != null && offhand.length > 0) {
            inv.setItemInOffHand(offhand[0]);
        }

        for (ItemStack extra : currentItems) {
            if (extra != null && !extra.getType().isAir()) {
                Map<Integer, ItemStack> overflow = inv.addItem(extra);
                overflow.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
            }
        }

        player.setLevel(data.getSavedExpLevel());
        player.setExp(data.getSavedExpProgress());
        player.updateInventory();

        data.setSavedInventoryBase64(null);
        data.setSavedArmorBase64(null);
        data.setSavedOffhandBase64(null);
    }

    public String serializeItems(ItemStack[] items) {
        if (items == null) return "";
        byte[] bytes = ItemStack.serializeItemsAsBytes(items);
        return Base64.getEncoder().encodeToString(bytes);
    }

    public ItemStack[] deserializeItems(String base64) {
        if (base64 == null || base64.isBlank()) return new ItemStack[0];
        byte[] bytes = Base64.getDecoder().decode(base64);
        return ItemStack.deserializeItemsFromBytes(bytes);
    }

    public String serializeLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().getName() + ";" + loc.getX() + ";" + loc.getY() + ";" + loc.getZ() + ";" + loc.getYaw() + ";" + loc.getPitch();
    }

    public Location deserializeLocation(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(";");
        if (parts.length < 4) return null;
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) return null;
        double x = Double.parseDouble(parts[1]);
        double y = Double.parseDouble(parts[2]);
        double z = Double.parseDouble(parts[3]);
        float yaw = parts.length > 4 ? Float.parseFloat(parts[4]) : 0f;
        float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0f;
        return new Location(world, x, y, z, yaw, pitch);
    }
}

