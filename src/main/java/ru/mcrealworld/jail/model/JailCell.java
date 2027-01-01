package ru.mcrealworld.jail.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class JailCell {
    private final int id;
    private final String name;
    private String prisonName = "default";
    private final String worldName;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;
    private Integer chestX;
    private Integer chestY;
    private Integer chestZ;

    public Integer getChestX() { return chestX; }
    public Integer getChestY() { return chestY; }
    public Integer getChestZ() { return chestZ; }
    public boolean hasChest() { return chestX != null && chestY != null && chestZ != null; }

    public void setChest(Integer cx, Integer cy, Integer cz) {
        this.chestX = cx;
        this.chestY = cy;
        this.chestZ = cz;
    }

    public boolean isChestAt(int x, int y, int z) {
        return hasChest() && chestX == x && chestY == y && chestZ == z;
    }


    private final List<int[]> signs = new ArrayList<>();
    private UUID occupantUuid;

    public JailCell(int id, String name, String worldName, double x, double y, double z, float yaw, float pitch,
                    Integer signX, Integer signY, Integer signZ, UUID occupantUuid) {
        this.id = id;
        this.name = name;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        if (signX != null && signY != null && signZ != null) {
            this.signs.add(new int[]{signX, signY, signZ});
        }
        this.occupantUuid = occupantUuid;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getPrisonName() { return prisonName != null ? prisonName : "default"; }
    public void setPrisonName(String prisonName) {
        this.prisonName = (prisonName != null && !prisonName.isBlank()) ? prisonName.toLowerCase() : "default";
    }
    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }

    public List<int[]> getSigns() {
        return Collections.unmodifiableList(signs);
    }

    public boolean hasSigns() {
        return !signs.isEmpty();
    }

    public void addSign(int sx, int sy, int sz) {
        for (int[] existing : signs) {
            if (existing[0] == sx && existing[1] == sy && existing[2] == sz) return;
        }
        signs.add(new int[]{sx, sy, sz});
    }

    public void clearSigns() {
        signs.clear();
    }

    public String serializeSigns() {
        if (signs.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (int[] s : signs) {
            if (!sb.isEmpty()) sb.append(";");
            sb.append(s[0]).append(",").append(s[1]).append(",").append(s[2]);
        }
        return sb.toString();
    }

    public void loadSignsFromString(String raw) {
        if (raw == null || raw.isBlank()) return;
        for (String part : raw.split(";")) {
            String[] coords = part.trim().split(",");
            if (coords.length == 3) {
                try {
                    addSign(Integer.parseInt(coords[0]), Integer.parseInt(coords[1]), Integer.parseInt(coords[2]));
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    public List<Location> toSignLocations() {
        if (signs.isEmpty()) return List.of();
        World world = Bukkit.getWorld(worldName);
        if (world == null) return List.of();
        List<Location> list = new ArrayList<>(signs.size());
        for (int[] s : signs) {
            list.add(new Location(world, s[0], s[1], s[2]));
        }
        return list;
    }

    public UUID getOccupantUuid() { return occupantUuid; }
    public void setOccupantUuid(UUID occupantUuid) { this.occupantUuid = occupantUuid; }
    public boolean isOccupied() { return occupantUuid != null; }

    public Location toLocation() {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, x, y, z, yaw, pitch);
    }
}
