package com.driveguardbackup;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

public class CommandRegistry {
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("drivebackup")
            .requires(src -> src.hasPermissionLevel(4))
            .then(CommandManager.literal("now").executes(ctx -> {
                boolean started = DriveGuardMod.BACKUP_MANAGER.triggerNow();
                ctx.getSource().sendFeedback(
                    () -> Text.literal(started ? "Backup started." : "Backup already running."), true
                );
                return 1;
            }))
            .then(CommandManager.literal("reload").executes(ctx -> {
                DriveGuardMod.BACKUP_MANAGER.reload();
                ctx.getSource().sendFeedback(() -> Text.literal("DriveGuardBackup config reloaded."), true);
                return 1;
            }))
            .then(CommandManager.literal("status").executes(ctx -> {
                ctx.getSource().sendFeedback(
                    () -> Text.literal(DriveGuardMod.BACKUP_MANAGER.getStatusSummary()), false
                );
                return 1;
            }))
        );
    }
}

