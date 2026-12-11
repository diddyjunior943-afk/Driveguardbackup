package com.driveguardbackup;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.FileContent;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.DriveScopes;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

public class GoogleDriveUploader {
    private final BackupConfig config;

    public GoogleDriveUploader(BackupConfig config) {
        this.config = config;
    }

    private Drive buildClient() throws Exception {
        Path credPath = Path.of(config.credentialsFilePath);
        try (InputStream in = Files.newInputStream(credPath)) {
            GoogleCredentials creds = GoogleCredentials.fromStream(in)
                .createScoped(Collections.singleton(DriveScopes.DRIVE));
            return new Drive.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                GsonFactory.getDefaultInstance(),
                new HttpCredentialsAdapter(creds)
            ).setApplicationName("DriveGuardBackup").build();
        }
    }

    public void uploadAndPrune(Path zipPath) throws Exception {
        Drive drive = buildClient();
        File meta = new File();
        meta.setName(zipPath.getFileName().toString());
        meta.setParents(Collections.singletonList(config.googleDriveFolderId));

        FileContent media = new FileContent("application/zip", zipPath.toFile());
        drive.files().create(meta, media)
            .setSupportsAllDrives(true)
            .setFields("id,name")
            .execute();

        String q = "'" + config.googleDriveFolderId + "' in parents and trashed = false and name contains 'backup-'";
        FileList list = drive.files().list()
            .setQ(q)
            .setOrderBy("createdTime asc")
            .setSupportsAllDrives(true)
            .setIncludeItemsFromAllDrives(true)
            .setFields("files(id,name,createdTime)")
            .execute();

        List<File> files = list.getFiles();
        if (files == null) return;
        int excess = files.size() - Math.max(1, config.maxBackupsToKeep);
        for (int i = 0; i < excess; i++) {
            drive.files().delete(files.get(i).getId()).setSupportsAllDrives(true).execute();
        }
    }
          }
              
