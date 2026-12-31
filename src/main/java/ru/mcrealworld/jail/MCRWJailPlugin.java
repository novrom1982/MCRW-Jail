package ru.mcrealworld.jail;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Location;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import ru.mcrealworld.jail.command.*;
import ru.mcrealworld.jail.listener.EscapeWorldListener;
import ru.mcrealworld.jail.listener.PrisonerRestrictionListener;
import ru.mcrealworld.jail.manager.*;
import ru.mcrealworld.jail.storage.DatabaseManager;
import ru.mcrealworld.jail.storage.LegacyImporter;
import ru.mcrealworld.jail.util.LangManager;

public class MCRWJailPlugin extends JavaPlugin {

    private static MCRWJailPlugin instance;

    private LangManager langManager;
    private DatabaseManager databaseManager;
    private LegacyImporter legacyImporter;
    private CellManager cellManager;
    private InventoryVaultManager inventoryVaultManager;
    private RewardBarrelManager rewardBarrelManager;
    private EscapeGuardManager escapeGuardManager;
    private JailManager jailManager;
    private VoteManager voteManager;
    private QuestChatManager questChatManager;
    private Economy economy;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.langManager = new LangManager(this);
        this.databaseManager = new DatabaseManager(this);
        if (!this.databaseManager.init()) {
            getLogger().severe("Отключение MCRW-Jail из-за ошибки подключения к БД!");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        setupEconomy();

        this.legacyImporter = new LegacyImporter(this);
        this.inventoryVaultManager = new InventoryVaultManager(this);
        this.cellManager = new CellManager(this);
        this.rewardBarrelManager = new RewardBarrelManager(this);
        this.escapeGuardManager = new EscapeGuardManager(this);
        this.jailManager = new JailManager(this);
        this.voteManager = new VoteManager(this);
        this.questChatManager = new QuestChatManager(this);

        registerCommands();
        getServer().getPluginManager().registerEvents(new PrisonerRestrictionListener(this), this);
        getServer().getPluginManager().registerEvents(new EscapeWorldListener(this), this);

        getLogger().info("MCRW-Jail успешно запущен!");
    }

    @Override
    public void onDisable() {
        if (jailManager != null) {
            jailManager.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        instance = null;
    }

    private void registerCommands() {
        var jailCmd = new JailCommand(this);
        getCommand("jail").setExecutor(jailCmd);
        getCommand("jail").setTabCompleter(jailCmd);

        var unjailCmd = new UnjailCommand(this);
        getCommand("unjail").setExecutor(unjailCmd);
        getCommand("unjail").setTabCompleter(unjailCmd);

        var unjailForceCmd = new UnjailForceCommand(this);
        getCommand("unjailforce").setExecutor(unjailForceCmd);
        getCommand("unjailforce").setTabCompleter(unjailForceCmd);

        var payCmd = new JailPayCommand(this);
        getCommand("jailpay").setExecutor(payCmd);
        getCommand("jailpay").setTabCompleter(payCmd);

        var voteCmd = new JailVoteCommand(this);
        getCommand("jailvote").setExecutor(voteCmd);
        getCommand("jailvote").setTabCompleter(voteCmd);

        var statusCmd = new JailStatusCommand(this);
        getCommand("jailstatus").setExecutor(statusCmd);
        getCommand("jailsurrender").setExecutor(statusCmd);

        var adminCmd = new JailAdminCommand(this);
        getCommand("jailadmin").setExecutor(adminCmd);
        getCommand("jailadmin").setTabCompleter(adminCmd);
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
        }
    }

    public boolean isInsidePrison(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        String prisonWorld = getConfig().getString("prison.world", "world");
        if (!loc.getWorld().getName().equalsIgnoreCase(prisonWorld)) return false;

        int minX = getConfig().getInt("prison.perimeter.min.x");
        int minY = getConfig().getInt("prison.perimeter.min.y");
        int minZ = getConfig().getInt("prison.perimeter.min.z");
        int maxX = getConfig().getInt("prison.perimeter.max.x");
        int maxY = getConfig().getInt("prison.perimeter.max.y");
        int maxZ = getConfig().getInt("prison.perimeter.max.z");

        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        return x >= Math.min(minX, maxX) && x <= Math.max(minX, maxX)
                && y >= Math.min(minY, maxY) && y <= Math.max(minY, maxY)
                && z >= Math.min(minZ, maxZ) && z <= Math.max(minZ, maxZ);
    }

    public static MCRWJailPlugin getInstance() { return instance; }
    public LangManager getLangManager() { return langManager; }
    public DatabaseManager getDatabaseManager() { return databaseManager; }
    public LegacyImporter getLegacyImporter() { return legacyImporter; }
    public CellManager getCellManager() { return cellManager; }
    public InventoryVaultManager getInventoryVaultManager() { return inventoryVaultManager; }
    public RewardBarrelManager getRewardBarrelManager() { return rewardBarrelManager; }
    public EscapeGuardManager getEscapeGuardManager() { return escapeGuardManager; }
    public JailManager getJailManager() { return jailManager; }
    public VoteManager getVoteManager() { return voteManager; }
    public QuestChatManager getQuestChatManager() { return questChatManager; }
    public Economy getEconomy() { return economy; }
}
