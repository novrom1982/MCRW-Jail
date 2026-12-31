package ru.mcrealworld.jail.manager;

import org.bukkit.entity.Player;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class QuestChatManager {

    private record PhraseProgress(int count, long lastMessageAt) {}

    private final MCRWJailPlugin plugin;
    private final Map<UUID, PhraseProgress> progressMap = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();

    public QuestChatManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Проверяет сообщение игрока. Возвращает true, если сообщение нужно скрыть из общего чата.
     */
    public boolean handleChatMessage(Player player, String plainMessage) {
        if (!plugin.getConfig().getBoolean("quest.enabled", true)) return false;

        UUID uuid = player.getUniqueId();
        if (plugin.getJailManager().isJailed(uuid)) return false;

        String trigger = plugin.getConfig().getString("quest.trigger-phrase", "Хочу в тюрьму").trim();
        if (!plainMessage.trim().equalsIgnoreCase(trigger)) {
            progressMap.remove(uuid);
            return false;
        }

        long now = System.currentTimeMillis();
        long cdEnd = cooldownUntil.getOrDefault(uuid, 0L);
        if (now < cdEnd) {
            long leftSec = (cdEnd - now) / 1000L;
            plugin.getLangManager().send(player, "quest.cooldown", Map.of("time", TimeParser.formatSeconds(leftSec)));
            return true;
        }

        long timeoutMs = plugin.getConfig().getLong("quest.phrase-timeout-seconds", 30L) * 1000L;
        int required = plugin.getConfig().getInt("quest.required-repeats", 5);
        int hideAfter = plugin.getConfig().getInt("quest.hide-trigger-from-chat-after", 1);

        PhraseProgress prev = progressMap.get(uuid);
        int nextCount = (prev != null && (now - prev.lastMessageAt) <= timeoutMs) ? prev.count + 1 : 1;

        if (nextCount >= required) {
            progressMap.remove(uuid);
            long cdSec = TimeParser.parseToSeconds(plugin.getConfig().getString("quest.cooldown", "24h"));
            if (cdSec > 0) {
                cooldownUntil.put(uuid, now + cdSec * 1000L);
            }

            long questDuration = TimeParser.parseToSeconds(plugin.getConfig().getString("quest.jail-time", "45m"));
            String reason = plugin.getConfig().getString("quest.reason", "Квест: Побег из тюрьмы");

            // Посадку выполняем в основном потоке сервера
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (plugin.getJailManager().jailPlayer(uuid, player.getName(), questDuration, reason, "[Quest]", JailType.QUEST, true, false)) {
                    plugin.getLangManager().send(player, "quest.started");
                }
            });
            return true;
        } else {
            progressMap.put(uuid, new PhraseProgress(nextCount, now));
            plugin.getLangManager().send(player, "quest.progress", Map.of("left", String.valueOf(required - nextCount)));
            return nextCount > hideAfter;
        }
    }
}
