package ru.mcrealworld.jail.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.UUID;

public class JailCell {
    private final int id;
    private final String name;
    private final String worldName;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;

    private Integer signX;
    private Integer signY;
    private Integer signZ;

    private UUID occupantUuid;

    private String prisonName = "default";

    public String getPrisonName() { return prisonName != null ? prisonName : "default"; }
    public void setPrisonName(String prisonName) { this.prisonName = (prisonName != null && !prisonName.isBlank()) ? prisonName.toLowerCase() : "default"; }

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
        this.signX = signX;
        this.signY = signY;
        this.signZ = signZ;
        this.occupantUuid = occupantUuid;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }

    public Integer getSignX() { return signX; }
    public Integer getSignY() { return signY; }
    public Integer getSignZ() { return signZ; }
    public void setSignCoords(Integer sx, Integer sy, Integer sz) {
        this.signX = sx;
        this.signY = sy;
        this.signZ = sz;
    }
    public boolean hasSign() {
        return signX != null && signY != null && signZ != null;
    }

    public UUID getOccupantUuid() { return occupantUuid; }
    public void setOccupantUuid(UUID occupantUuid) { this.occupantUuid = occupantUuid; }
    public boolean isOccupied() { return occupantUuid != null; }

    public Location toLocation() {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, x, y, z, yaw, pitch);
    }

    public Location toSignLocation() {
        if (!hasSign()) return null;
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, signX, signY, signZ);
    }
}
