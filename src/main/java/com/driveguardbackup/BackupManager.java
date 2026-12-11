package com.driveguardbackup;

import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BackupManager {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ScheduledExecutorService scheduler;
    private MinecraftServer server;
    private volatile BackupConfig config;
    private volatile String lastStatus = "No backup run yet";
    private volatile Instant nextRun = null;

    public BackupManager(BackupConfig config) {
        this.config = config;
    }

    public synchronized void start(MinecraftServer server) {
        this.server = server;
        schedule();
    }

    public synchronized void reload() {
        this.config = BackupConfig.load();
        schedule();
    }

    public synchronized void stop() {
        if (scheduler != null) scheduler.shutdownNow();
    }

    private void schedule() {
        if (scheduler != null) scheduler.shutdownNow();
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DriveGuard-Backup");
            t.setDaemon(true);
            return t;
        });
        long periodSec = Math.max(60L, Math.round(config.backupIntervalHours * 3600.0));
        nextRun = Instant.now().plusSeconds(periodSec);
        scheduler.scheduleAtFixedRate(() -> runBackup(false), periodSec, periodSec, TimeUnit.SECONDS);
    }

    public boolean triggerNow() {
        if (scheduler == null || running.get()) return false;
        scheduler.execute(() -> runBackup(true));
        return true;
    }

    public String getStatusSummary() {
        return "Last: " + lastStatus + " | Next: " + (nextRun == null ? "unscheduled" : nextRun);
    }

    private void runBackup(boolean manual) {
        if (server == null || !running.compareAndSet(false, true)) return;
        Path tempZip = null;
        try {
            lastStatus = "Running...";
            runOnServerThread("save-off");
            runOnServerThread("save-all flush");

            Path root = server.getRunDirectory().toPath().toAbsolutePath().normalize();
            Path tempDir = root.resolve("driveguard-temp");
            Files.createDirectories(tempDir);
            tempZip = tempDir.resolve("backup-" + LocalDateTime.now().format(TS) + ".zip");

            zipFolders(root, tempZip);
            runOnServerThread("save-on");

            GoogleDriveUploader uploader = new GoogleDriveUploader(config);
            uploader.uploadAndPrune(tempZip);
            lastStatus = "OK (" + tempZip.getFileName() + ")";
            DriveGuardMod.LOGGER.info("Backup uploaded: {}", tempZip.getFileName());
        } catch (Exception e) {
            lastStatus = "FAILED: " + e.getMessage();
            DriveGuardMod.LOGGER.error("Backup failed", e);
            runOnServerThread("save-on");
        } finally {
            if (tempZip != null) {
                try { Files.deleteIfExists(tempZip); } catch (IOException ignored) {}
            }
            long periodSec = Math.max(60L, Math.round(config.backupIntervalHours * 3600.0));
            if (!manual) nextRun = Instant.now().plusSeconds(periodSec);
            running.set(false);
        }
    }

    private void runOnServerThread(String command) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        server.execute(() -> {
            try {
                server.getCommandManager().executeWithPrefix(server.getCommandSource(), command);
            } finally {
                done.complete(null);
            }
        });
        try { done.get(30, TimeUnit.SECONDS); } catch (Exception ignored) {}
    }

    private void zipFolders(Path root, Path outZip) throws IOException {
        try (OutputStream fos = Files.newOutputStream(outZip); ZipOutputStream zos = new ZipOutputStream(fos)) {
            for (String folder : config.foldersToBackup) {
                Path target = root.resolve(folder);
                if (!Files.exists(target)) continue;
                Files.walkFileTree(target, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        if (file.getFileName().toString().equals("session.lock")) return FileVisitResult.CONTINUE;
                        String entryName = root.relativize(file).toString().replace('\\', '/');
                        zos.putNextEntry(new ZipEntry(entryName));
                        Files.copy(file, zos);
                        zos.closeEntry();
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        }
    }
          }
                       
