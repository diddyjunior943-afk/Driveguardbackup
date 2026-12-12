package com.driveguardbackup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class BackupConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path CONFIG_PATH = FabricLoader.getInstance()
        .getConfigDir().resolve("driveguardbackup.json");

    public double backupIntervalHours = 24.0;
    public int maxBackupsToKeep = 3;
    public String endpoint = "https://backblazeb2.com";
    public String bucket = "YOUR_BUCKET_NAME";
    public String accessKey = "PASTE_KEY_ID";
    public String secretKey = "PASTE_APPLICATION_KEY";
    public List<String> foldersToBackup = List.of("world", "config");

    public static BackupConfig load() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                BackupConfig loaded = GSON.fromJson(Files.readString(CONFIG_PATH), BackupConfig.class);
                if (loaded != null) return loaded;
            }
            BackupConfig def = new BackupConfig();
            def.save();
            return def;
        } catch (Exception e) {
            DriveGuardMod.LOGGER.error("Failed to load config, using defaults", e);
            return new BackupConfig();
        }
    }

    public void save() throws IOException {
        Files.createDirectories(CONFIG_PATH.getParent());
        Files.writeString(CONFIG_PATH, GSON.toJson(this));
    }
}
