package ru.mcrealworld.jail.listener;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;
import ru.mcrealworld.jail.manager.InventoryVaultManager;

import java.util.Arrays;
import java.util.UUID;

public class ConfiscateChestListener implements Listener {

    private final MCRWJailPlugin plugin;

    public ConfiscateChestListener(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    private static class ConfiscateHolder implements InventoryHolder {
        private final UUID ownerUuid;
        private Inventory inventory;

        ConfiscateHolder(UUID ownerUuid) {
            this.ownerUuid = ownerUuid;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onChestInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        if (clicked.getType() != Material.CHEST && clicked.getType() != Material.TRAPPED_CHEST) return;

        Player player = event.getPlayer();
        if (!plugin.isInsidePrison(clicked.getLocation())) return;

        // 1. Доступ администратора/создателя тюрьмы (mcrwjail.create) к занятому сундуку
        if (player.hasPermission("mcrwjail.create")) {
            for (JailCell cell : plugin.getCellManager().getAllCells()) {
                if (!cell.isOccupied()) continue;
                if (matchesCellChest(clicked, cell)) {
                    PrisonerData targetData = plugin.getJailManager().getPrisoner(cell.getOccupantUuid());
                    if (targetData != null) {
                        event.setCancelled(true);
                        openVirtualConfiscate(player, targetData, cell);
                        return;
                    }
                }
            }
        }

        // 2. Доступ самого заключённого к своему сундуку
        PrisonerData data = plugin.getJailManager().getPrisoner(player.getUniqueId());
        if (data == null || data.getCellId() <= 0) return;

        JailCell cell = plugin.getCellManager().getCell(data.getCellId());
        if (cell == null || !matchesCellChest(clicked, cell)) return;

        event.setCancelled(true);
        openVirtualConfiscate(player, data, cell);
    }

    private boolean matchesCellChest(Block clicked, JailCell cell) {
        if (cell.hasChest()) {
            Block saved = clicked.getWorld().getBlockAt(cell.getChestX(), cell.getChestY(), cell.getChestZ());
            if (isSameChest(clicked, saved)) return true;
        }
        return hasCellSignAttached(clicked, cell);
    }


    private boolean hasCellSignAttached(Block chestBlock, JailCell cell) {
        for (int[] s : cell.getSigns()) {
            Block signBlock = chestBlock.getWorld().getBlockAt(s[0], s[1], s[2]);
            if (signBlock.getBlockData() instanceof org.bukkit.block.data.type.WallSign wallSign) {
                Block attached = signBlock.getRelative(wallSign.getFacing().getOppositeFace());
                if (isSameChest(chestBlock, attached)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isSameChest(Block b1, Block b2) {
        if (b1.getX() == b2.getX() && b1.getY() == b2.getY() && b1.getZ() == b2.getZ()) return true;
        if (b1.getState() instanceof org.bukkit.block.Chest c1
                && c1.getInventory().getHolder() instanceof org.bukkit.block.DoubleChest dc) {
            if (dc.getLeftSide() instanceof org.bukkit.block.Chest left
                    && left.getX() == b2.getX() && left.getY() == b2.getY() && left.getZ() == b2.getZ()) {
                return true;
            }
            if (dc.getRightSide() instanceof org.bukkit.block.Chest right
                    && right.getX() == b2.getX() && right.getY() == b2.getY() && right.getZ() == b2.getZ()) {
                return true;
            }
        }
        return false;
    }

    private void openVirtualConfiscate(Player player, PrisonerData data, JailCell cell) {
        ConfiscateHolder holder = new ConfiscateHolder(player.getUniqueId());
        Inventory gui = Bukkit.createInventory(holder, 45, Component.text("Склад: " + cell.getName()));
        holder.inventory = gui;

        InventoryVaultManager vault = plugin.getInventoryVaultManager();
        ItemStack[] storage = vault.deserializeItems(data.getSavedInventoryBase64());
        ItemStack[] armor = vault.deserializeItems(data.getSavedArmorBase64());
        ItemStack[] offhand = vault.deserializeItems(data.getSavedOffhandBase64());

        for (int i = 0; i < Math.min(36, storage.length); i++) {
            gui.setItem(i, storage[i]);
        }
        for (int i = 0; i < Math.min(4, armor.length); i++) {
            gui.setItem(36 + i, armor[i]);
        }
        if (offhand.length > 0) {
            gui.setItem(40, offhand[0]);
        }

        player.openInventory(gui);
    }

    @EventHandler
    public void onVirtualClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof ConfiscateHolder holder)) return;
        PrisonerData data = plugin.getJailManager().getPrisoner(holder.ownerUuid);
        if (data == null) return;

        ItemStack[] contents = event.getInventory().getContents();
        ItemStack[] storage = Arrays.copyOfRange(contents, 0, 36);
        ItemStack[] armor = Arrays.copyOfRange(contents, 36, 40);
        ItemStack[] offhand = new ItemStack[]{contents[40]};

        InventoryVaultManager vault = plugin.getInventoryVaultManager();
        data.setSavedInventoryBase64(vault.serializeItems(storage));
        data.setSavedArmorBase64(vault.serializeItems(armor));
        data.setSavedOffhandBase64(vault.serializeItems(offhand));
        plugin.getDatabaseManager().savePrisoner(data);
    }
}
