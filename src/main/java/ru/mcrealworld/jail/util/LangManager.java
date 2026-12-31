package ru.mcrealworld.jail.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import ru.mcrealworld.jail.MCRWJailPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class LangManager {

    private final MCRWJailPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private FileConfiguration langConfig;

    public LangManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        String lang = plugin.getConfig().getString("language", "ru_RU");
        File langDir = new File(plugin.getDataFolder(), "lang");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        saveDefaultIfMissing("lang/ru_RU.yml");
        saveDefaultIfMissing("lang/en_US.yml");

        File target = new File(langDir, lang + ".yml");
        if (!target.exists()) {
            target = new File(langDir, "ru_RU.yml");
        }
        this.langConfig = YamlConfiguration.loadConfiguration(target);
    }

    private void saveDefaultIfMissing(String resourcePath) {
        File file = new File(plugin.getDataFolder(), resourcePath);
        if (!file.exists() && plugin.getResource(resourcePath) != null) {
            plugin.saveResource(resourcePath, false);
        }
    }

    public Component get(String path, Map<String, String> placeholders) {
        String raw = langConfig.getString(path, "<red>Missing lang: " + path + "</red>");
        String prefix = langConfig.getString("prefix", "");
        String full = raw.replace("%prefix%", prefix);

        List<TagResolver> resolvers = new ArrayList<>();
        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                resolvers.add(Placeholder.parsed(entry.getKey(), entry.getValue()));
            }
        }
        return miniMessage.deserialize(full, resolvers.toArray(new TagResolver[0]));
    }

    public void send(CommandSender sender, String path) {
        send(sender, path, Map.of());
    }

    public void send(CommandSender sender, String path, Map<String, String> placeholders) {
        String raw = langConfig.getString(path, "<red>Missing lang: " + path + "</red>");
        String prefix = langConfig.getString("prefix", "");
        List<TagResolver> resolvers = new ArrayList<>();
        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                resolvers.add(Placeholder.parsed(entry.getKey(), entry.getValue()));
            }
        }
        Component comp = miniMessage.deserialize(prefix + raw, resolvers.toArray(new TagResolver[0]));
        sender.sendMessage(comp);
    }

    public MiniMessage getMiniMessage() {
        return miniMessage;
    }
}
