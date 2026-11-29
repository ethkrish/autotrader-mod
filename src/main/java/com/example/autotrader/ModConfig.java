package com.example.autotrader;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Persisted settings, mirrors the shape of WhyEnchant's ModConfig:
 * saved block positions, a few tunables, loaded once as a singleton
 * and written back to disk whenever something changes.
 */
public class ModConfig {

    public static class SavedPos {
        public int x, y, z;
        public String dim = "minecraft:overworld";

        public SavedPos() {}

        public SavedPos(int x, int y, int z, String dim) {
            this.x = x; this.y = y; this.z = z; this.dim = dim;
        }

        public net.minecraft.core.BlockPos toBlockPos() {
            return new net.minecraft.core.BlockPos(x, y, z);
        }
    }

    /** Where to stand to right-click the villager. */
    public SavedPos villagerPos;
    /** Which way to face once there: north/south/east/west. */
    public String villagerFace = "north";
    /** Index into the villager's trade list (0 = first offer). */
    public int tradeSlot = 0;

    /** Chest the bought items get dropped off at. */
    public SavedPos depositChest;
    /** Optional chest to pull emeralds from when you run low. */
    public SavedPos emeraldChest;
    /** Stop buying below this many emeralds and go restock instead. */
    public int lowEmeraldThreshold = 3;

    public int clickDelayTicks = 4;
    public int restockWaitSec = 20;
    public int maxTradesPerVisit = 12;
    public boolean hudEnabled = true;

    /** Session counters, not persisted. */
    public transient int bought = 0;
    public transient int emeraldsSpent = 0;
    public transient int restocks = 0;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("autotrader.json");
    }

    private static ModConfig instance;

    public static ModConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static ModConfig load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                ModConfig cfg = GSON.fromJson(Files.readString(f), ModConfig.class);
                if (cfg != null) return cfg;
            }
        } catch (IOException ignored) {}
        return new ModConfig();
    }

    public void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(this));
        } catch (IOException ignored) {}
    }

    public boolean isReady() {
        return villagerPos != null && depositChest != null;
    }
}
