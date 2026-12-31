package ru.mcrealworld.jail.storage;

import org.bukkit.configuration.ConfigurationSection;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.JailCell;

import java.sql.*;
import java.util.UUID;

public class LegacyImporter {

    private final MCRWJailPlugin plugin;

    public LegacyImporter(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    public String importFromLegacy() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("legacy-import");
        if (sec == null || !sec.getBoolean("enabled", false)) {
            return "Импорт отключён в config.yml (legacy-import.enabled: false).";
        }

        String host = sec.getString("host", "localhost");
        int port = sec.getInt("port", 3306);
        String dbName = sec.getString("database", "jail");
        String user = sec.getString("username", "root");
        String pass = sec.getString("password", "");
        String oldPrefix = sec.getString("table-prefix", "j3_");
        boolean importRecords = sec.getBoolean("import-records", true);
        String defaultWorld = plugin.getConfig().getString("prison.world", "world");

        String url = "jdbc:mysql://" + host + ":" + port + "/" + dbName + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8";
        int cellsCount = 0;
        int recordsCount = 0;

        try (Connection oldConn = DriverManager.getConnection(url, user, pass)) {
            String cellSql = "SELECT cellid, name, `tp.x`, `tp.y`, `tp.z`, `tp.yaw`, `tp.pitch`, signs FROM "
                    + oldPrefix + "cells ORDER BY cellid ASC";

            try (PreparedStatement ps = oldConn.prepareStatement(cellSql); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString("name");
                    double x = rs.getDouble("tp.x");
                    double y = rs.getDouble("tp.y");
                    double z = rs.getDouble("tp.z");
                    float yaw = rs.getFloat("tp.yaw");
                    float pitch = rs.getFloat("tp.pitch");
                    String signsRaw = rs.getString("signs");

                    Integer sx = null, sy = null, sz = null;
                    if (signsRaw != null && !signsRaw.isBlank()) {
                        String firstSign = signsRaw.split(";")[0].trim();
                        String[] parts = firstSign.split(",");
                        try {
                            if (parts.length == 4) {
                                sx = (int) Math.floor(Double.parseDouble(parts[1]));
                                sy = (int) Math.floor(Double.parseDouble(parts[2]));
                                sz = (int) Math.floor(Double.parseDouble(parts[3]));
                            } else if (parts.length == 3) {
                                sx = (int) Math.floor(Double.parseDouble(parts[0]));
                                sy = (int) Math.floor(Double.parseDouble(parts[1]));
                                sz = (int) Math.floor(Double.parseDouble(parts[2]));
                            }
                        } catch (NumberFormatException ignored) {}
                    }

                    JailCell cell = new JailCell(0, name, defaultWorld, x, y, z, yaw, pitch, sx, sy, sz, null);
                    plugin.getDatabaseManager().saveCell(cell);
                    cellsCount++;
                }
            }

            plugin.getCellManager().reloadCells();

            if (importRecords) {
                String recSql = "SELECT * FROM " + oldPrefix + "records";
                try (PreparedStatement ps = oldConn.prepareStatement(recSql); ResultSet rs = ps.executeQuery()) {
                    ResultSetMetaData meta = rs.getMetaData();
                    SetCols cols = SetCols.from(meta);

                    while (rs.next()) {
                        String pName = cols.has("playerName") ? rs.getString("playerName")
                                : (cols.has("player") ? rs.getString("player") : "Unknown");
                        String uuidStr = cols.has("uuid") ? rs.getString("uuid") : null;
                        UUID uuid = null;
                        if (uuidStr != null && uuidStr.length() == 36) {
                            try { uuid = UUID.fromString(uuidStr); } catch (IllegalArgumentException ignored) {}
                        }
                        String jailer = cols.has("jailer") ? rs.getString("jailer") : "CONSOLE";
                        String reason = cols.has("reason") ? rs.getString("reason") : "Импорт";
                        long timeSec = cols.has("time") ? rs.getLong("time") / 1000L : 0L;

                        plugin.getDatabaseManager().insertRecord(uuid, pName,
                                jailer != null ? jailer : "CONSOLE",
                                reason != null ? reason : "Импорт", timeSec, JailType.RULE);
                        recordsCount++;
                    }
                } catch (SQLException e) {
                    plugin.getLogger().warning("Таблица записей пропущена при импорте: " + e.getMessage());
                }
            }

            return "Успешно импортировано камер: " + cellsCount + ", записей истории: " + recordsCount + ". Старую БД можно удалять!";
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка импорта из старой БД: " + e.getMessage());
            return "Ошибка подключения/чтения старой БД: " + e.getMessage();
        }
    }

    private record SetCols(java.util.Set<String> names) {
        static SetCols from(ResultSetMetaData meta) throws SQLException {
            java.util.Set<String> set = new java.util.HashSet<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                set.add(meta.getColumnLabel(i).toLowerCase());
            }
            return new SetCols(set);
        }
        boolean has(String col) { return names.contains(col.toLowerCase()); }
    }
}
