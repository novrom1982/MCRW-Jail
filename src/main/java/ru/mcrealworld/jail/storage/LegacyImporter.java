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

        String url = "jdbc:mysql://" + host + ":" + port + "/" + dbName + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8";
        int cellsCount = 0;
        int recordsCount = 0;

        try (Connection oldConn = DriverManager.getConnection(url, user, pass)) {
            // 1. Импорт камер и их табличек из j3_cells
            String cellSql = "SELECT name, world, x, y, z, yaw, pitch, signs FROM " + oldPrefix + "cells ORDER BY id ASC";
            try (PreparedStatement ps = oldConn.prepareStatement(cellSql); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString("name");
                    String world = rs.getString("world");
                    double x = rs.getDouble("x");
                    double y = rs.getDouble("y");
                    double z = rs.getDouble("z");
                    float yaw = rs.getFloat("yaw");
                    float pitch = rs.getFloat("pitch");
                    String signsRaw = rs.getString("signs");

                    Integer sx = null, sy = null, sz = null;
                    // Старый формат signs: "world,x,y,z;" или "x,y,z;"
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

                    JailCell cell = new JailCell(0, name, world, x, y, z, yaw, pitch, sx, sy, sz, null);
                    plugin.getDatabaseManager().saveCell(cell);
                    cellsCount++;
                }
            }

            // 2. Перезагружаем камеры в CellManager
            plugin.getCellManager().reloadCells();

            // 3. Импорт истории нарушений из j3_records (если включено)
            if (importRecords) {
                String recSql = "SELECT playerName, uuid, jailer, reason, time FROM " + oldPrefix + "records";
                try (PreparedStatement ps = oldConn.prepareStatement(recSql); ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String pName = rs.getString("playerName");
                        String uuidStr = rs.getString("uuid");
                        UUID uuid = null;
                        if (uuidStr != null && uuidStr.length() == 36) {
                            try { uuid = UUID.fromString(uuidStr); } catch (IllegalArgumentException ignored) {}
                        }
                        String jailer = rs.getString("jailer");
                        String reason = rs.getString("reason");
                        long timeSec = rs.getLong("time") / 1000L; // в старом Jail время хранилось в мс
                        plugin.getDatabaseManager().insertRecord(uuid, pName, jailer != null ? jailer : "CONSOLE",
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
}
