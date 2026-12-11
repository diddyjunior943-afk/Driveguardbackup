# DriveGuardBackup

A server-side Fabric mod for Minecraft 1.20.1 / Java 17. It archives configured server folders, uploads the archive to a Google Drive folder, and prunes old Drive backups.

## Build

1. Install a 64-bit JDK 17 and verify `java -version` reports 17.
2. Install Gradle 8.6 or use an IDE with Gradle support.
3. From this directory run `gradle build` (Windows: `gradle.bat build`).
4. Install `build/libs/driveguardbackup-1.0.0.jar` in the dedicated server's `mods` directory alongside Fabric API. This is the remapped, shaded mod jar.

The project uses Fabric Loom and Shadow. Google API, OAuth and HTTP client dependencies are shaded into the final remapped jar; players connecting to the server do not need this mod because `environment` is `server`.

## Google Cloud setup (service account)

1. Open https://console.cloud.google.com/ and create or select a Google Cloud project.
2. In **APIs & Services → Library**, enable **Google Drive API**.
3. Open **IAM & Admin → Service Accounts**, create a service account, and create a JSON key. Download the key securely.
4. On the server, create `config/driveguard-credentials.json` and place the downloaded JSON key there. Restrict filesystem permissions so only the server account can read it. Never commit or share this file.
5. Create a folder in Google Drive. Copy its folder ID from the URL (`https://drive.google.com/drive/folders/FOLDER_ID`).
6. Share that folder with the service account's `client_email` from the JSON key, granting **Editor** access. A service account does not automatically see your personal Drive folders.
7. Start the server once. It creates `config/driveguardbackup.json`. Set `googleDriveFolderId` to the folder ID and keep `authType` as `service_account`.
8. Restart the server or run `/drivebackup reload`, then run `/drivebackup status`. The connection should report Connected.

**Storage note:** service-account-owned files are stored in the service account's Drive storage. Sharing an existing folder with the service account lets it write into that folder; for organizational/shared-drive scenarios, ensure the account has the appropriate shared-drive membership and permissions.

## OAuth2 alternative

Set `authType` to `oauth2` and point `credentialsFilePath` at a Google **authorized-user credentials JSON** containing a refresh token (not merely an OAuth client-secrets file). The Google Auth library refreshes access tokens when needed. Generate and protect this file using a trusted OAuth consent flow with the Drive scope. The same folder permissions and API enablement requirements apply.

## Configuration

`config/driveguardbackup.json` is generated on first launch:

```json
{
  "backupIntervalHours": 24.0,
  "maxBackupsToKeep": 3,
  "googleDriveFolderId": "YOUR_FOLDER_ID_HERE",
  "authType": "service_account",
  "credentialsFilePath": "config/driveguard-credentials.json",
  "foldersToBackup": ["world", "config", "mods"]
}
```

`backupIntervalHours` accepts decimal values (for example `0.5` = 30 minutes). `foldersToBackup` entries are paths relative to the server directory, except `world`, which resolves to the active Minecraft save directory. Missing folders are skipped. The mod only archives the configured folders.

## Commands (OP level 4)

- `/drivebackup now` — queue an immediate backup.
- `/drivebackup reload` — reload the JSON config and restart the automatic timer.
- `/drivebackup status` — show last result, next scheduled time, running state and cached Drive connectivity.

## Operational notes

- `save-off` and `save-all flush` are executed on the Minecraft server thread before the worker begins reading world files. `save-on` is scheduled back onto the server thread in a `finally` path.
- ZIP compression, Drive upload, Drive listing and retention deletion run on one dedicated daemon worker thread.
- The server remains playable during compression. Since it is not paused, this is not a transactional filesystem snapshot: in-memory gameplay continues while disk autosaving is disabled. For a guaranteed point-in-time snapshot, use a maintenance window with players disconnected or a filesystem snapshot facility.
- The `save-all flush` command itself performs Minecraft's flush on the server thread and can take time proportional to world size/storage performance. The mod cannot make that vanilla operation asynchronous safely.
- Archives are deleted locally only after Drive confirms a successful upload. Failed uploads leave the ZIP in `.driveguard-temp` for recovery rather than destroying the only copy.
- Retention only deletes files in the configured Drive folder whose names match this mod's `backup-YYYY-MM-DD_HH-mm-ss.zip` pattern. Do not place unrelated files using that naming convention in the same folder.
- Back up the credentials file separately and keep it outside public repositories. Revoke the service-account key if it is exposed.

The configured Google credentials JSON is deliberately excluded from the ZIP even when it resides under `config/`. This prevents private service-account keys or OAuth refresh tokens from being copied into cloud backups.
