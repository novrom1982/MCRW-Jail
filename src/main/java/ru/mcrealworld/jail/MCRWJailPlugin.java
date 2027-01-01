package ru.mcrealworld.jail;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Location;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import ru.mcrealworld.jail.command.*;
import ru.mcrealworld.jail.listener.ConfiscateChestListener;
import ru.mcrealworld.jail.listener.EscapeWorldListener;
import ru.mcrealworld.jail.listener.PrisonerRestrictionListener;
import ru.mcrealworld.jail.manager.*;
import ru.mcrealworld.jail.storage.DatabaseManager;
import ru.mcrealworld.jail.util.LangManager;
import ru.mcrealworld.jail.manager.InventoryVaultManager;

public class MCRWJailPlugin extends JavaPlugin {

    private static MCRWJailPlugin instance;

    private LangManager langManager;
    private DatabaseManager databaseManager;
    private PrisonManager prisonManager;
    private CellManager cellManager;
    private InventoryVaultManager inventoryVaultManager;
    private RewardContainerManager rewardContainerManager;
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

        this.inventoryVaultManager = new InventoryVaultManager(this);
        this.prisonManager = new PrisonManager(this);
        this.cellManager = new CellManager(this);
        this.rewardContainerManager = new RewardContainerManager(this);
        this.escapeGuardManager = new EscapeGuardManager(this);
        this.jailManager = new JailManager(this);
        this.voteManager = new VoteManager(this);
        this.questChatManager = new QuestChatManager(this);

        registerCommands();
        getServer().getPluginManager().registerEvents(new PrisonerRestrictionListener(this), this);
        getServer().getPluginManager().registerEvents(new EscapeWorldListener(this), this);
        getServer().getPluginManager().registerEvents(new ConfiscateChestListener(this), this);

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
        return prisonManager != null && prisonManager.isInsideAnyPrison(loc);
    }

    public static MCRWJailPlugin getInstance() { return instance; }
    public LangManager getLangManager() { return langManager; }
    public DatabaseManager getDatabaseManager() { return databaseManager; }
    public PrisonManager getPrisonManager() { return prisonManager; }
    public CellManager getCellManager() { return cellManager; }
    public InventoryVaultManager getInventoryVaultManager() { return inventoryVaultManager; }
    public RewardContainerManager getRewardContainerManager() { return rewardContainerManager; }
    public EscapeGuardManager getEscapeGuardManager() { return escapeGuardManager; }
    public JailManager getJailManager() { return jailManager; }
    public VoteManager getVoteManager() { return voteManager; }
    public QuestChatManager getQuestChatManager() { return questChatManager; }
    public Economy getEconomy() { return economy; }
}
