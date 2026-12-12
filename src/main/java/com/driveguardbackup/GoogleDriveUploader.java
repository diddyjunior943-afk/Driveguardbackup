package com.driveguardbackup;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.net.URI;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public class GoogleDriveUploader {
    private final BackupConfig config;

    public GoogleDriveUploader(BackupConfig config) {
        this.config = config;
    }

    private String extractRegion(String endpoint) {
        String host = URI.create(endpoint.trim()).getHost();
        if (host != null && host.startsWith("s3.")) {
            String[] parts = host.split("\\.");
            if (parts.length >= 2) return parts[1];
        }
        return "us-east-1";
    }

    public void uploadAndPrune(Path zipPath) {
        String endpoint = config.endpoint.trim();
        AwsBasicCredentials creds = AwsBasicCredentials.create(
            config.accessKey.trim(),
            config.secretKey.trim()
        );

        try (S3Client s3 = S3Client.builder()
            .endpointOverride(URI.create(endpoint))
            .region(Region.of(extractRegion(endpoint)))
            .credentialsProvider(StaticCredentialsProvider.create(creds))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build()) {

            String key = zipPath.getFileName().toString();
            s3.putObject(
                PutObjectRequest.builder()
                    .bucket(config.bucket.trim())
                    .key(key)
                    .contentType("application/zip")
                    .build(),
                RequestBody.fromFile(zipPath)
            );

            List<S3Object> backups = s3.listObjectsV2(
                ListObjectsV2Request.builder()
                    .bucket(config.bucket.trim())
                    .prefix("backup-")
                    .build()
            ).contents().stream()
                .filter(obj -> obj.key().endsWith(".zip"))
                .sorted(Comparator.comparing(S3Object::key))
                .toList();

            int excess = backups.size() - Math.max(1, config.maxBackupsToKeep);
            for (int i = 0; i < excess; i++) {
                s3.deleteObject(
                    DeleteObjectRequest.builder()
                        .bucket(config.bucket.trim())
                        .key(backups.get(i).key())
                        .build()
                );
            }
        }
    }
}
