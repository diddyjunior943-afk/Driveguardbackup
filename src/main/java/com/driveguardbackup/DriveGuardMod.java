package com.driveguardbackup;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DriveGuardMod implements DedicatedServerModInitializer {
    public static final String MOD_ID = "driveguardbackup";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static BackupManager BACKUP_MANAGER;

    @Override
    public void onInitializeServer() {
        BackupConfig config = BackupConfig.load();
        BACKUP_MANAGER = new BackupManager(config);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            CommandRegistry.register(dispatcher)
        );

        ServerLifecycleEvents.SERVER_STARTED.register(server -> BACKUP_MANAGER.start(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> BACKUP_MANAGER.stop());
        LOGGER.info("DriveGuardBackup initialized.");
    }
}

