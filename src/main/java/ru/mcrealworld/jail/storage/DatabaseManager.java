package ru.mcrealworld.jail.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import ru.mcrealworld.jail.MCRWJailPlugin;
import ru.mcrealworld.jail.api.JailType;
import ru.mcrealworld.jail.model.JailCell;
import ru.mcrealworld.jail.model.Prison;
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
                CREATE TABLE IF NOT EXISTS %sprisons (
                    name VARCHAR(64) PRIMARY KEY,
                    world VARCHAR(64) NOT NULL,
                    min_x INT NOT NULL,
                    min_y INT NOT NULL,
                    min_z INT NOT NULL,
                    max_x INT NOT NULL,
                    max_y INT NOT NULL,
                    max_z INT NOT NULL,
                    rel_x DOUBLE NULL,
                    rel_y DOUBLE NULL,
                    rel_z DOUBLE NULL,
                    rel_yaw FLOAT NULL,
                    rel_pitch FLOAT NULL,
                    sizo_x DOUBLE NULL,
                    sizo_y DOUBLE NULL,
                    sizo_z DOUBLE NULL,
                    sizo_yaw FLOAT NULL,
                    sizo_pitch FLOAT NULL
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """.formatted(prefix));

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS %scells (
                    id INT PRIMARY KEY AUTO_INCREMENT,
                    prison_name VARCHAR(64) NOT NULL DEFAULT 'default',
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
                    prison_name VARCHAR(64) NOT NULL DEFAULT 'default',
                    jail_type VARCHAR(16) NOT NULL,
                    cell_id INT NOT NULL,
                    remaining_seconds BIGINT NOT NULL,
                    reason VARCHAR(255) NOT NULL,
                    jailer VARCHAR(64) NOT NULL,
                    no_pay BOOLEAN NOT NULL DEFAULT FALSE,
                    wipe_inventory BOOLEAN NOT NULL DEFAULT FALSE,
                    `escaped` BOOLEAN NOT NULL DEFAULT FALSE,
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

            try {
                st.executeUpdate("ALTER TABLE " + prefix + "cells ADD COLUMN prison_name VARCHAR(64) NOT NULL DEFAULT 'default'");
            } catch (SQLException ignored) {}
            try {
                st.executeUpdate("ALTER TABLE " + prefix + "prisoners ADD COLUMN prison_name VARCHAR(64) NOT NULL DEFAULT 'default'");
            } catch (SQLException ignored) {}
            try {
                st.executeUpdate("ALTER TABLE " + prefix + "cells ADD COLUMN signs TEXT NULL");
            } catch (SQLException ignored) {}
            try {
                st.executeUpdate("ALTER TABLE " + prefix + "cells ADD COLUMN chest_x INT NULL, ADD COLUMN chest_y INT NULL, ADD COLUMN chest_z INT NULL");
            } catch (SQLException ignored) {}
        }
    }
    public List<Prison> loadAllPrisons() {
        List<Prison> list = new ArrayList<>();
        String sql = "SELECT * FROM " + prefix + "prisons";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Prison p = new Prison(
                        rs.getString("name"),
                        rs.getString("world"),
                        rs.getInt("min_x"), rs.getInt("min_y"), rs.getInt("min_z"),
                        rs.getInt("max_x"), rs.getInt("max_y"), rs.getInt("max_z")
                );
                World w = Bukkit.getWorld(p.getWorldName());
                if (w != null && rs.getObject("rel_x") != null) {
                    p.setReleaseLocation(new Location(w,
                            rs.getDouble("rel_x"), rs.getDouble("rel_y"), rs.getDouble("rel_z"),
                            rs.getFloat("rel_yaw"), rs.getFloat("rel_pitch")));
                }
                if (w != null && rs.getObject("sizo_x") != null) {
                    p.setSizoLocation(new Location(w,
                            rs.getDouble("sizo_x"), rs.getDouble("sizo_y"), rs.getDouble("sizo_z"),
                            rs.getFloat("sizo_yaw"), rs.getFloat("sizo_pitch")));
                }
                list.add(p);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка загрузки тюрем: " + e.getMessage());
        }
        return list;
    }

    public void savePrison(Prison p) {
        String sql = """
            INSERT INTO %sprisons (
                name, world, min_x, min_y, min_z, max_x, max_y, max_z,
                rel_x, rel_y, rel_z, rel_yaw, rel_pitch,
                sizo_x, sizo_y, sizo_z, sizo_yaw, sizo_pitch
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                world=VALUES(world), min_x=VALUES(min_x), min_y=VALUES(min_y), min_z=VALUES(min_z),
                max_x=VALUES(max_x), max_y=VALUES(max_y), max_z=VALUES(max_z),
                rel_x=VALUES(rel_x), rel_y=VALUES(rel_y), rel_z=VALUES(rel_z),
                rel_yaw=VALUES(rel_yaw), rel_pitch=VALUES(rel_pitch),
                sizo_x=VALUES(sizo_x), sizo_y=VALUES(sizo_y), sizo_z=VALUES(sizo_z),
                sizo_yaw=VALUES(sizo_yaw), sizo_pitch=VALUES(sizo_pitch)
        """.formatted(prefix);
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getName());
            ps.setString(2, p.getWorldName());
            ps.setInt(3, p.getMinX());
            ps.setInt(4, p.getMinY());
            ps.setInt(5, p.getMinZ());
            ps.setInt(6, p.getMaxX());
            ps.setInt(7, p.getMaxY());
            ps.setInt(8, p.getMaxZ());

            setNullableDouble(ps, 9, p.getReleaseX());
            setNullableDouble(ps, 10, p.getReleaseY());
            setNullableDouble(ps, 11, p.getReleaseZ());
            setNullableFloat(ps, 12, p.getReleaseYaw());
            setNullableFloat(ps, 13, p.getReleasePitch());

            setNullableDouble(ps, 14, p.getSizoX());
            setNullableDouble(ps, 15, p.getSizoY());
            setNullableDouble(ps, 16, p.getSizoZ());
            setNullableFloat(ps, 17, p.getSizoYaw());
            setNullableFloat(ps, 18, p.getSizoPitch());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка сохранения тюрьмы " + p.getName() + ": " + e.getMessage());
        }
    }

    private void setNullableDouble(PreparedStatement ps, int idx, Double val) throws SQLException {
        if (val != null) ps.setDouble(idx, val); else ps.setNull(idx, Types.DOUBLE);
    }

    private void setNullableFloat(PreparedStatement ps, int idx, Float val) throws SQLException {
        if (val != null) ps.setFloat(idx, val); else ps.setNull(idx, Types.FLOAT);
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
                JailCell cell = new JailCell(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getString("world"),
                        rs.getDouble("x"),
                        rs.getDouble("y"),
                        rs.getDouble("z"),
                        rs.getFloat("yaw"),
                        rs.getFloat("pitch"),
                        sx, sy, sz, occ
                );
                cell.setPrisonName(rs.getString("prison_name"));
                list.add(cell);
                cell.loadSignsFromString(rs.getString("signs"));
                if (rs.getObject("chest_x") != null) {
                    cell.setChest(rs.getInt("chest_x"), rs.getInt("chest_y"), rs.getInt("chest_z"));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Ошибка загрузки камер: " + e.getMessage());
        }
        return list;
    }

    public void saveCell(JailCell cell) {
        String sql = """
            INSERT INTO %scells (prison_name, name, world, x, y, z, yaw, pitch, sign_x, sign_y, sign_z, signs, chest_x, chest_y, chest_z, occupant_uuid)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            prison_name=VALUES(prison_name), world=VALUES(world), x=VALUES(x), y=VALUES(y), z=VALUES(z),
            yaw=VALUES(yaw), pitch=VALUES(pitch), sign_x=VALUES(sign_x), sign_y=VALUES(sign_y),
            sign_z=VALUES(sign_z), signs=VALUES(signs), chest_x=VALUES(chest_x), chest_y=VALUES(chest_y),
            chest_z=VALUES(chest_z), occupant_uuid=VALUES(occupant_uuid)
        """.formatted(prefix);
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cell.getPrisonName());
            ps.setString(2, cell.getName());
            ps.setString(3, cell.getWorldName());
            ps.setDouble(4, cell.getX());
            ps.setDouble(5, cell.getY());
            ps.setDouble(6, cell.getZ());
            ps.setFloat(7, cell.getYaw());
            ps.setFloat(8, cell.getPitch());
            if (cell.hasSigns()) {
                int[] first = cell.getSigns().getFirst();
                ps.setInt(9, first[0]);
                ps.setInt(10, first[1]);
                ps.setInt(11, first[2]);
            } else {
                ps.setNull(9, Types.INTEGER);
                ps.setNull(10, Types.INTEGER);
                ps.setNull(11, Types.INTEGER);
            }
            ps.setString(12, cell.serializeSigns());
            if (cell.hasChest()) {
                ps.setInt(13, cell.getChestX());
                ps.setInt(14, cell.getChestY());
                ps.setInt(15, cell.getChestZ());
            } else {
                ps.setNull(13, Types.INTEGER);
                ps.setNull(14, Types.INTEGER);
                ps.setNull(15, Types.INTEGER);
            }
            ps.setString(16, cell.getOccupantUuid() != null ? cell.getOccupantUuid().toString() : null);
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
                data.setPrisonName(rs.getString("prison_name"));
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
                uuid, player_name, prison_name, jail_type, cell_id, remaining_seconds, reason, jailer,
                no_pay, wipe_inventory, `escaped`, waves_cleared, next_wave_ts,
                prev_location, inv_base64, armor_base64, offhand_base64, exp_level, exp_progress
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                player_name=VALUES(player_name), prison_name=VALUES(prison_name), jail_type=VALUES(jail_type),
                cell_id=VALUES(cell_id), remaining_seconds=VALUES(remaining_seconds), reason=VALUES(reason),
                jailer=VALUES(jailer), no_pay=VALUES(no_pay), wipe_inventory=VALUES(wipe_inventory),
                `escaped`=VALUES(`escaped`), waves_cleared=VALUES(waves_cleared), next_wave_ts=VALUES(next_wave_ts),
                prev_location=VALUES(prev_location), inv_base64=VALUES(inv_base64),
                armor_base64=VALUES(armor_base64), offhand_base64=VALUES(offhand_base64),
                exp_level=VALUES(exp_level), exp_progress=VALUES(exp_progress)
        """.formatted(prefix);
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getUuid().toString());
            ps.setString(2, p.getPlayerName());
            ps.setString(3, p.getPrisonName());
            ps.setString(4, p.getType().name());
            ps.setInt(5, p.getCellId());
            ps.setLong(6, p.getRemainingSeconds());
            ps.setString(7, p.getReason());
            ps.setString(8, p.getJailer());
            ps.setBoolean(9, p.isNoPay());
            ps.setBoolean(10, p.isWipeInventory());
            ps.setBoolean(11, p.isEscaped());
            ps.setInt(12, p.getWavesCleared());
            ps.setLong(13, p.getNextWaveTimestamp());
            ps.setString(14, p.getPreviousLocationSerialized());
            ps.setString(15, p.getSavedInventoryBase64());
            ps.setString(16, p.getSavedArmorBase64());
            ps.setString(17, p.getSavedOffhandBase64());
            ps.setInt(18, p.getSavedExpLevel());
            ps.setFloat(19, p.getSavedExpProgress());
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
