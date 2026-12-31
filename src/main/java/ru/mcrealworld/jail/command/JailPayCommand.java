package ru.mcrealworld.jail.command;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.model.PrisonerData;

import java.util.List;
import java.util.Map;

public class JailPayCommand implements CommandExecutor, TabCompleter {

    private final MCRWJailPlugin plugin;

    public JailPayCommand(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player payer)) {
            sender.sendMessage("Команда доступна только игрокам.");
            return true;
        }
        if (!plugin.getConfig().getBoolean("jailpay.enabled", true)) {
            plugin.getLangManager().send(payer, "pay.disabled");
            return true;
        }

        Economy econ = plugin.getEconomy();
        if (econ == null) {
            payer.sendMessage("§cЭкономика Vault не подключена.");
            return true;
        }

        UUIDAndName targetInfo;
        boolean payingForSelf;

        if (args.length == 0) {
            targetInfo = new UUIDAndName(payer.getUniqueId(), payer.getName());
            payingForSelf = true;
        } else {
            OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(args[0]);
            if (off == null) off = Bukkit.getOfflinePlayer(args[0]);
            String name = off.getName() != null ? off.getName() : args[0];
            targetInfo = new UUIDAndName(off.getUniqueId(), name);
            payingForSelf = off.getUniqueId().equals(payer.getUniqueId());
        }

        PrisonerData data = plugin.getJailManager().getPrisoner(targetInfo.uuid);
        if (data == null) {
            plugin.getLangManager().send(payer, "jail.not-jailed", Map.of("player", targetInfo.name));
            return true;
        }

        // Проверяем флаг nopay и разрешённые режимы ареста (блокирует выкуп как для самого себя, так и для друзей!)
        List<String> allowedTypes = plugin.getConfig().getStringList("jailpay.allowed-types");
        if (data.isNoPay() || !allowedTypes.contains(data.getType().name())) {
            plugin.getLangManager().send(payer, "pay.nopay-active");
            return true;
        }

        double cost;
        if (data.isInfinite()) {
            cost = plugin.getConfig().getDouble("jailpay.infinite-price", 10000.0);
            if (cost < 0) {
                plugin.getLangManager().send(payer, "pay.infinite-not-allowed");
                return true;
            }
        } else {
            double perMin = plugin.getConfig().getDouble("jailpay.price-per-minute", 10.0);
            double minutes = Math.max(1.0, Math.ceil(data.getRemainingSeconds() / 60.0));
            cost = minutes * perMin;
        }

        String costFormatted = String.format("%.2f", cost);
        if (!econ.has(payer, cost)) {
            plugin.getLangManager().send(payer, "pay.not-enough-money", Map.of("cost", costFormatted));
            return true;
        }

        econ.withdrawPlayer(payer, cost);
        boolean teleportToExit = !data.isEscaped();
        plugin.getJailManager().releasePlayer(targetInfo.uuid, teleportToExit);

        if (payingForSelf) {
            plugin.getLangManager().send(payer, "pay.success-self", Map.of("cost", costFormatted));
        } else {
            plugin.getLangManager().send(payer, "pay.success-other", Map.of(
                    "player", targetInfo.name,
                    "cost", costFormatted
            ));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        return plugin.getJailManager().getAllPrisoners().stream()
                .filter(p -> !p.isNoPay())
                .map(PrisonerData::getPlayerName)
                .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                .toList();
    }

    private record UUIDAndName(java.util.UUID uuid, String name) {}
}
