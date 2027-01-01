package ru.mcrealworld.jail.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.util.TimeParser;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class VoteManager {

    private final MCRWJailPlugin plugin;
    private UUID targetUuid;
    private String targetName;
    private String reason;
    private final Set<UUID> yesVoters = new HashSet<>();
    private BukkitTask activeTask;
    private final Set<UUID> noVoters = new HashSet<>();

    public VoteManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isVoteActive() {
        return targetUuid != null;
    }

    public void startVote(Player initiator, Player target, String customReason) {
        if (!plugin.getConfig().getBoolean("jailvote.enabled", true)) return;

        if (isVoteActive()) {
            plugin.getLangManager().send(initiator, "vote.already-running");
            return;
        }
        if (target.hasPermission("mcrwjail.bypass")) {
            plugin.getLangManager().send(initiator, "jail.bypass-protected");
            return;
        }
        if (plugin.getJailManager().isJailed(target.getUniqueId())) {
            plugin.getLangManager().send(initiator, "jail.already-jailed", Map.of("player", target.getName()));
            return;
        }

        this.targetUuid = target.getUniqueId();
        this.targetName = target.getName();
        this.reason = (customReason != null && !customReason.isBlank())
                ? customReason
                : plugin.getConfig().getString("jailvote.reason", "ст.3 п.4 (Голосование игроков)");
        this.yesVoters.clear();
        this.noVoters.clear();
        this.yesVoters.add(initiator.getUniqueId());

        int needed = plugin.getConfig().getInt("jailvote.min-yes-votes", 4);
        for (Player online : Bukkit.getOnlinePlayers()) {
            plugin.getLangManager().send(online, "vote.started", Map.of(
                    "initiator", initiator.getName(),
                    "target", targetName,
                    "reason", reason
            ));
        }

        if (yesVoters.size() >= needed) {
            finishVote(true);
            return;
        }

        long durationSec = TimeParser.parseToSeconds(plugin.getConfig().getString("jailvote.duration", "180s"));
        if (durationSec <= 0) durationSec = 180L;

        this.activeTask = Bukkit.getScheduler().runTaskLater(plugin, () -> finishVote(false), durationSec * 20L);
    }

    public void castYesVote(Player voter) {
        if (!isVoteActive()) return;
        UUID uuid = voter.getUniqueId();
        if (yesVoters.contains(uuid) || noVoters.contains(uuid)) {
            plugin.getLangManager().send(voter, "vote.already-voted");
            return;
        }
        yesVoters.add(uuid);
        int needed = plugin.getConfig().getInt("jailvote.min-yes-votes", 4);
        plugin.getLangManager().send(voter, "vote.voted", Map.of(
                "current", String.valueOf(yesVoters.size()),
                "needed", String.valueOf(needed)
        ));

        if (yesVoters.size() >= needed) {
            finishVote(true);
        }
    }

    public void castNoVote(Player voter) {
        if (!isVoteActive()) return;
        UUID uuid = voter.getUniqueId();
        if (yesVoters.contains(uuid) || noVoters.contains(uuid)) {
            plugin.getLangManager().send(voter, "vote.already-voted");
            return;
        }
        noVoters.add(uuid);
        plugin.getLangManager().send(voter, "vote.voted-no", Map.of(
                "yes", String.valueOf(yesVoters.size()),
                "no", String.valueOf(noVoters.size())
        ));
    }

    private void finishVote(boolean passed) {
        if (activeTask != null) {
            activeTask.cancel();
            activeTask = null;
        }
        if (targetUuid == null) return;

        UUID tUuid = this.targetUuid;
        String tName = this.targetName;
        String tReason = this.reason;
        this.targetUuid = null;
        this.targetName = null;
        this.reason = null;
        this.yesVoters.clear();
        this.noVoters.clear();

        if (passed) {
            long jailSec = TimeParser.parseToSeconds(plugin.getConfig().getString("jailvote.jail-time", "30m"));
            boolean sendToSizo = plugin.getConfig().getBoolean("jailvote.send-to-sizo", true);
            JailType type = sendToSizo ? JailType.SIZO : JailType.RULE;

            plugin.getJailManager().jailPlayer(tUuid, tName, jailSec, tReason, "[JailVote]", type, false, false);
            for (Player online : Bukkit.getOnlinePlayers()) {
                plugin.getLangManager().send(online, "vote.passed", Map.of(
                        "target", tName,
                        "time", TimeParser.formatSeconds(jailSec)
                ));
            }
        } else {
            for (Player online : Bukkit.getOnlinePlayers()) {
                plugin.getLangManager().send(online, "vote.failed", Map.of("target", tName));
            }
        }
    }
}
