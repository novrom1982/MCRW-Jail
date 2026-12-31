package ru.mcrealworld.jail.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public class Prison {
    private final String name;
    private String worldName;
    private int minX, minY, minZ;
    private int maxX, maxY, maxZ;

    private Double releaseX, releaseY, releaseZ;
    private Float releaseYaw, releasePitch;

    private Double sizoX, sizoY, sizoZ;
    private Float sizoYaw, sizoPitch;

    public Prison(String name, String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.name = name.toLowerCase();
        this.worldName = worldName;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public String getName() { return name; }
    public String getWorldName() { return worldName; }
    public void setWorldName(String worldName) { this.worldName = worldName; }

    public int getMinX() { return minX; }
    public int getMinY() { return minY; }
    public int getMinZ() { return minZ; }
    public int getMaxX() { return maxX; }
    public int getMaxY() { return maxY; }
    public int getMaxZ() { return maxZ; }

    public void setPerimeter(String worldName, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.worldName = worldName;
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);
    }

    public boolean contains(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) return false;
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        return x >= Math.min(minX, maxX) && x <= Math.max(minX, maxX)
                && y >= Math.min(minY, maxY) && y <= Math.max(minY, maxY)
                && z >= Math.min(minZ, maxZ) && z <= Math.max(minZ, maxZ);
    }

    public void setReleaseLocation(Location loc) {
        if (loc == null) return;
        this.releaseX = loc.getX();
        this.releaseY = loc.getY();
        this.releaseZ = loc.getZ();
        this.releaseYaw = loc.getYaw();
        this.releasePitch = loc.getPitch();
    }

    public Location getReleaseLocation() {
        if (releaseX == null || releaseY == null || releaseZ == null) return null;
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, releaseX, releaseY, releaseZ,
                releaseYaw != null ? releaseYaw : 0f,
                releasePitch != null ? releasePitch : 0f);
    }

    public void setSizoLocation(Location loc) {
        if (loc == null) return;
        this.sizoX = loc.getX();
        this.sizoY = loc.getY();
        this.sizoZ = loc.getZ();
        this.sizoYaw = loc.getYaw();
        this.sizoPitch = loc.getPitch();
    }

    public Location getSizoLocation() {
        if (sizoX == null || sizoY == null || sizoZ == null) return null;
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, sizoX, sizoY, sizoZ,
                sizoYaw != null ? sizoYaw : 0f,
                sizoPitch != null ? sizoPitch : 0f);
    }

    public Double getReleaseX() { return releaseX; }
    public Double getReleaseY() { return releaseY; }
    public Double getReleaseZ() { return releaseZ; }
    public Float getReleaseYaw() { return releaseYaw; }
    public Float getReleasePitch() { return releasePitch; }

    public Double getSizoX() { return sizoX; }
    public Double getSizoY() { return sizoY; }
    public Double getSizoZ() { return sizoZ; }
    public Float getSizoYaw() { return sizoYaw; }
    public Float getSizoPitch() { return sizoPitch; }
}
