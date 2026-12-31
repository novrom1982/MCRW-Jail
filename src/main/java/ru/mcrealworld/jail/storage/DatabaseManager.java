package ru.mcrealworld.jail.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.PrisonerData;

import java.sql.*;
import java.util.*;

public class DatabaseManager {

    private final MCRWJailPlugin plugin;
    private HikariDataSource dataSource;
    private String prefix;

    public DatabaseManager(MCRWJailPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean init() {
        ConfigurationSection db = plugin.getConfig().getConfigurationSection("database");
        if (db == null) return false;

        this.prefix = db.getString("table-prefix", "mcrw_jail_");
        String host = db.getString("host", "localhost");
        int port = db.getInt("port", 3306);
        String database = db.getString("database", "mcrw_jail");
        String user = db.getString("username", "root");
        String password = db.getString("password", "");
        int poolSize = db.getInt("pool-size", 5);

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8");
        config.setUsername(user);
        config.setPassword(password);
        config.setMaximumPoolSize(poolSize);
        config.setPoolName("MCRW-Jail-Pool");

        try {
            this.dataSource = new HikariDataSource(config);
            createTables();
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("Не удалось подключиться к MySQL: " + e.getMessage());
            return false;
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public String getPrefix() {
        return prefix;
    }

    private void createTables() throws SQLException {
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS %scells (
                    id INT PRIMARY KEY AUTO_INCREMENT,
                    name VARCHAR(64) NOT NULL UNIQUE,
                    world VARCHAR(64) NOT NULL,
                    x DOUBLE NOT NULL,
                    y DOUBLE NOT NULL,
                    z DOUBLE NOT NULL,
                    yaw FLOAT NOT NULL,
                    pitch FLOAT NOT NULL,
                    sign_x INT NULL,
                    sign_y INT NULL,
                    sign_z INT NULL,
                    occupant_uuid VARCHAR(36) NULL
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """.formatted(prefix));

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS %sprisoners (
                    uuid VARCHAR(36) PRIMARY KEY,
                    player_name VARCHAR(32) NOT NULL,
                    jail_type VARCHAR(16) NOT NULL,
                    cell_id INT NOT NULL,
                    remaining_seconds BIGINT NOT NULL,
                    reason VARCHAR(255) NOT NULL,
                    jailer VARCHAR(64) NOT NULL,
                    no_pay BOOLEAN NOT NULL DEFAULT FALSE,
                    wipe_inventory BOOLEAN NOT NULL DEFAULT FALSE,
                    escaped BOOLEAN NOT NULL DEFAULT FALSE,
                    waves_cleared INT NOT NULL DEFAULT 0,
                    next_wave_ts BIGINT NOT NULL DEFAULT 0,
                    prev_location TEXT NULL,
                    inv_base64 LONGTEXT NULL,
                    armor_base64 LONGTEXT NULL,
                    offhand_base64 LONGTEXT NULL,
                    exp_level INT NOT NULL DEFAULT 0,
                    exp_progress FLOAT NOT NULL DEFAULT 0
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """.formatted(prefix));

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS %srecords (
                    id INT PRIMARY KEY AUTO_INCREMENT,
                    uuid VARCHAR(36) NULL,
                    player_name VARCHAR(32) NOT NULL,
                    jailer VARCHAR(64) NOT NULL,
                    reason VARCHAR(255) NOT NULL,
                    duration_seconds BIGINT NOT NULL,
                    jail_type VARCHAR(16) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """.formatted(prefix));

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS %sreward_barrels (
                    id INT PRIMARY KEY AUTO_INCREMENT,
                    name VARCHAR(64) NOT NULL UNIQUE,
                    world VARCHAR(64) NOT NULL,
                    x INT NOT NULL,
                    y INT NOT NULL,
                    z INT NOT NULL,
                    items_base64 LONGTEXT NOT NULL
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """.formatted(prefix));
        }
    }

    public List<JailCell> loadAllCells() {
        List<JailCell> list = new ArrayList<>();
        String sql = "SELECT * FROM " + prefix + "cells ORDER BY id ASC";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String occStr = rs.getString("occupant_uuid");
                UUID occ = (occStr != null && !occStr.isBlank()) ? UUID.fromString(occStr) : null;
                Integer sx = rs.getObject("sign_x") != null ? rs.getInt("sign_x") : null;
                Integer sy = rs.getObject("sign_y") != null ? rs.getInt("sign_y") : null;
                Integer sz = rs.getObject("sign_z") != null ? rs.getInt("sign_z") : null;
                list.add(new JailCell(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("world"),
                        rs.getDouble("x"),
                        rs.getDouble("y"),
                        rs.getDouble("z"),
                        rs.getFloat("yaw"),
                        rs.getFloat("pitch"),
                        sx, sy, sz, occ
                ));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка загрузки камер: " + e.getMessage());
        }
        return list;
    }

    public void saveCell(JailCell cell) {
        String sql = """
            INSERT INTO %scells (name, world, x, y, z, yaw, pitch, sign_x, sign_y, sign_z, occupant_uuid)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            world=VALUES(world), x=VALUES(x), y=VALUES(y), z=VALUES(z), yaw=VALUES(yaw), pitch=VALUES(pitch),
            sign_x=VALUES(sign_x), sign_y=VALUES(sign_y), sign_z=VALUES(sign_z), occupant_uuid=VALUES(occupant_uuid)
        """.formatted(prefix);
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cell.getName());
            ps.setString(2, cell.getWorldName());
            ps.setDouble(3, cell.getX());
            ps.setDouble(4, cell.getY());
            ps.setDouble(5, cell.getZ());
            ps.setFloat(6, cell.getYaw());
            ps.setFloat(7, cell.getPitch());
            if (cell.hasSign()) {
                ps.setInt(8, cell.getSignX());
                ps.setInt(9, cell.getSignY());
                ps.setInt(10, cell.getSignZ());
            } else {
                ps.setNull(8, Types.INTEGER);
                ps.setNull(9, Types.INTEGER);
                ps.setNull(10, Types.INTEGER);
            }
            ps.setString(11, cell.getOccupantUuid() != null ? cell.getOccupantUuid().toString() : null);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка сохранения камеры " + cell.getName() + ": " + e.getMessage());
        }
    }

    public void updateCellOccupant(int cellId, UUID occupant) {
        String sql = "UPDATE " + prefix + "cells SET occupant_uuid = ? WHERE id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, occupant != null ? occupant.toString() : null);
            ps.setInt(2, cellId);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка обновления камеры #" + cellId + ": " + e.getMessage());
        }
    }
    public Map<UUID, PrisonerData> loadAllPrisoners() {
        Map<UUID, PrisonerData> map = new HashMap<>();
        String sql = "SELECT * FROM " + prefix + "prisoners";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                PrisonerData data = new PrisonerData(
                        uuid,
                        rs.getString("player_name"),
                        JailType.valueOf(rs.getString("jail_type")),
                        rs.getInt("cell_id"),
                        rs.getLong("remaining_seconds"),
                        rs.getString("reason"),
                        rs.getString("jailer"),
                        rs.getBoolean("no_pay"),
                        rs.getBoolean("wipe_inventory")
                );
                data.setEscaped(rs.getBoolean("escaped"));
                data.setWavesCleared(rs.getInt("waves_cleared"));
                data.setNextWaveTimestamp(rs.getLong("next_wave_ts"));
                data.setPreviousLocationSerialized(rs.getString("prev_location"));
                data.setSavedInventoryBase64(rs.getString("inv_base64"));
                data.setSavedArmorBase64(rs.getString("armor_base64"));
                data.setSavedOffhandBase64(rs.getString("offhand_base64"));
                data.setSavedExpLevel(rs.getInt("exp_level"));
                data.setSavedExpProgress(rs.getFloat("exp_progress"));
                map.put(uuid, data);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка загрузки заключённых: " + e.getMessage());
        }
        return map;
    }

    public void savePrisoner(PrisonerData p) {
        String sql = """
            INSERT INTO %sprisoners (
                uuid, player_name, jail_type, cell_id, remaining_seconds, reason, jailer,
                no_pay, wipe_inventory, escaped, waves_cleared, next_wave_ts,
                prev_location, inv_base64, armor_base64, offhand_base64, exp_level, exp_progress
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                player_name=VALUES(player_name), jail_type=VALUES(jail_type), cell_id=VALUES(cell_id),
                remaining_seconds=VALUES(remaining_seconds), reason=VALUES(reason), jailer=VALUES(jailer),
                no_pay=VALUES(no_pay), wipe_inventory=VALUES(wipe_inventory), escaped=VALUES(escaped),
                waves_cleared=VALUES(waves_cleared), next_wave_ts=VALUES(next_wave_ts),
                prev_location=VALUES(prev_location), inv_base64=VALUES(inv_base64),
                armor_base64=VALUES(armor_base64), offhand_base64=VALUES(offhand_base64),
                exp_level=VALUES(exp_level), exp_progress=VALUES(exp_progress)
        """.formatted(prefix);
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getUuid().toString());
            ps.setString(2, p.getPlayerName());
            ps.setString(3, p.getType().name());
            ps.setInt(4, p.getCellId());
            ps.setLong(5, p.getRemainingSeconds());
            ps.setString(6, p.getReason());
            ps.setString(7, p.getJailer());
            ps.setBoolean(8, p.isNoPay());
            ps.setBoolean(9, p.isWipeInventory());
            ps.setBoolean(10, p.isEscaped());
            ps.setInt(11, p.getWavesCleared());
            ps.setLong(12, p.getNextWaveTimestamp());
            ps.setString(13, p.getPreviousLocationSerialized());
            ps.setString(14, p.getSavedInventoryBase64());
            ps.setString(15, p.getSavedArmorBase64());
            ps.setString(16, p.getSavedOffhandBase64());
            ps.setInt(17, p.getSavedExpLevel());
            ps.setFloat(18, p.getSavedExpProgress());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка сохранения заключённого " + p.getPlayerName() + ": " + e.getMessage());
        }
    }

    public void deletePrisoner(UUID uuid) {
        String sql = "DELETE FROM " + prefix + "prisoners WHERE uuid = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка удаления заключённого: " + e.getMessage());
        }
    }

    public void insertRecord(UUID uuid, String playerName, String jailer, String reason, long duration, JailType type) {
        String sql = "INSERT INTO " + prefix + "records (uuid, player_name, jailer, reason, duration_seconds, jail_type) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid != null ? uuid.toString() : null);
            ps.setString(2, playerName);
            ps.setString(3, jailer);
            ps.setString(4, reason);
            ps.setLong(5, duration);
            ps.setString(6, type.name());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("Не удалось записать историю ареста: " + e.getMessage());
        }
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
