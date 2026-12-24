# DEATH PLAYER

**Your music, on your phone or in Google Drive.** An open-source Android player by [Yashraj Singh](https://github.com/itsyashraj32).

A single FLAC in my library takes up 50–70 MB. I wanted to keep my favourite albums on my phone and play the rest from Drive without converting everything first. That's why I built DEATH PLAYER. Bring your own files, change the design, or build your own player from this one.

[**Download the Android preview · v0.3.2**](https://github.com/itsyashraj32/death-player-android/releases/tag/v0.3.2) · [Google Drive setup](#google-drive) · [Build from source](#build-from-source) · [MIT license](LICENSE)

| Home | Playing | Collection | Menu |
|:---:|:---:|:---:|:---:|
| ![Home with recent albums](docs/screens/home.png) | ![Playing a local FLAC with embedded cover art](docs/screens/playing.png) | ![Collection combining phone and Drive tracks](docs/screens/collection.png) | ![Menu with appearance and source controls](docs/screens/menu.png) |

## Folder sync preview · 0.3.2

**Direct Google Drive sign-in is limited to approved testers.** Everyone can use local playback and **Menu → Choose files** with Android's Drive provider where available. You can keep your music private. The preview uses the same signing certificate as 0.3.1, so install it over that version to retain your library.

In a phone test, an approved account linked a private Drive folder, indexed 21 tracks and synced again. FLAC playback worked with some buffering. The player streams the original file without a lower-bitrate fallback. Try replaying a track with caching enabled or compare it with a local copy if you hear pauses.

### For approved Drive testers

Google may ask you to renew access after seven days in [Testing mode](https://support.google.com/cloud/answer/15549945). The app requests read access across Drive. It indexes the folder you choose. Review the request before granting access.

1. Go to **Menu → Link Drive folder**. Paste a folder URL and select **Choose account**. Keep the folder private. If authorization fails, the last attempted link stays under **Saved link · Not connected**. Choose **Connect** to retry or **Forget link** to remove it. The app saves the folder ID and any required resource key, discarding other URL parameters. Keep screenshots of folder links private.
2. After access succeeds, **Menu** shows the folder, account, link, track count and last refresh. Empty folders stay linked. **Sync** lets you retry a single folder and renew consent when needed. **Remove** unlinks it locally.
3. Upload a track to that folder or a subfolder. Reopen the app or tap **Refresh** in **Collection**. Directly linked music appears under **Drive** and **All**. Android folder selections appear under **Files**, and also **Drive** if recognised as Google Drive. Check your music filters if a format appears to be missing.
4. Refresh scans folder listings, including multiple pages, and sorts by title ignoring case. New, renamed and removed entries are reflected after a successful scan. A failed scan retains the previous list. Foreground refresh does not ask for account access, continuously poll Drive or rebuild the active playback queue. Tap a song to start a new queue. Hi-Res filtering may also read audio headers.
5. **Choose files** still grants access only to the selected files. Existing file selections cannot grant the app access to their parent folders. Folder access needs a one-time link even if some songs were already selected.

## Play your first track

1. On **Android 9 or newer**, download `DEATH-Player-0.3.2.apk` from the release. This is a test-signed preview. Compare the download with `SHA256SUMS.txt` before installing. On macOS, run `shasum -a 256 DEATH-Player-0.3.2.apk`.
2. Open the APK. If Android asks, allow installation for the app opening this file, then turn that permission back off after installation. No USB debugging is needed.
3. Enter a display name or continue as a guest. The heading inside the app reads **DEATH PLAYS**.
4. Open **Menu → Rescan device** to grant music access and find tracks. To select individual files without a full scan, use **Menu → Choose files**.
5. Tap a song in **Collection**. The current search or filter becomes your queue. Tap the mini-player for playback controls or the queue icon to see what's next.

| Screen | What you can do |
| --- | --- |
| Home | Return to recently played tracks. Tap search to find a title, artist or format. |
| Playing | Seek, shuffle, repeat, skip, open the queue or tap the heart to save a favourite. |
| Collection | Switch between All, Device, Files, Favourites and Drive. The three-dot menu on a linked item lets you forget the link without deleting the file. |
| Menu | Change the display name, theme, wallpaper, music filters, sources or cache settings. |

## Google Drive

**Start with Choose files.** This route worked in phone testing. Pasting a folder link uses a separate Google sign-in flow that needs a registered client and an approved test account. Making the folder public does not fix a sign-in error.

### Play from a private folder

1. In Google Drive, create a folder such as **My Music**. Upload audio you have the right to use and wait for the uploads to finish. Leave **General access** set to **Restricted**.
2. Open the Drive app on your phone and check that you can see the files in the intended account.
3. In DEATH PLAYER, open **Menu → Choose files**. Open the Android file picker's side menu, select **Drive**, then open your folder. Long-press a file to select several tracks and confirm.
4. Go to **Collection → Files** and tap a track. Recognised Drive items also appear under **Drive**. The provider may download a full file or limit seeking.

For a whole folder, try **Menu → Link Drive folder → Choose folder with Android**. Select the folder and grant read access if offered. Some providers only allow individual files. Use **Sync** after adding songs or **Remove** to unlink a folder. The originals remain in Drive.

### Paste a folder link

With [Google authorization configured](#configure-direct-drive-access), open the folder in Drive, select **Share → Copy link**, then open **Menu → Link Drive folder** in the player. Paste the folder URL or ID, tap **Choose account**, and approve access with an account that can read the folder. Look in **Collection → Drive** after indexing. Repeat for another account or folder.

If you intentionally want to share a folder of music you are allowed to distribute, use **Share → General access → Anyone with the link → Viewer → Copy link** in Drive. Anyone who gets that link can access the shared contents. Keep personal music private. [Google's folder sharing guide](https://support.google.com/drive/answer/7166529)

<details>
<summary>See Device, Files, Favourites and Drive</summary>

| Device | Files | Favourites | Drive |
|:---:|:---:|:---:|:---:|
| ![Device library](docs/screens/device.png) | ![Android picker files](docs/screens/files.png) | ![Empty favourites](docs/screens/favourites.png) | ![Drive tracks with fallback art](docs/screens/drive.png) |

</details>

## Graph, Scribble and music filters

| Scribble | Appearance | Music filters | Before playback |
|:---:|:---:|:---:|:---:|
| ![Hand-drawn frame around original artwork](docs/screens/scribble.png) | ![Dark theme with Scribble enabled](docs/screens/appearance.png) | ![FLAC and recording filters](docs/screens/filters.png) | ![Playing before selecting a track](docs/screens/idle.png) |

- Choose Menu → Appearance → System, Light or Dark. The default follows the phone. Change Scribble at onboarding or in Menu. Scribble centers the full cover inside a hand-drawn frame that follows the theme. Local files use embedded art or an Android thumbnail. For streams the player uses embedded artwork exposed by Media3 during playback. When artwork is unavailable, Scribble uses the original cat illustration and Graph uses the vinyl record. Available artwork takes priority.
- Graph is optional. Scribble hides the grid. A wallpaper takes precedence over the grid in either style. The app stores a scaled copy in private storage. Removing the wallpaper leaves the original file alone. Glass effects use translucent gradients.
- Music filters are saved on the phone. Open Menu → Music filters or the sliders in Collection. Select one or more formats. Leave them all off to see all formats. FLAC includes all resolutions. Hi-Res FLAC requires a STREAMINFO header reporting at least 24 bits per sample and 44.1 kHz. This does not detect upsampling or guarantee bit-perfect output. Unreadable headers are excluded in Hi-Res mode. The first check may take time and use mobile data.
- Hide recordings and Hide WhatsApp audio are independent and enabled by default. They use Android recording flags, filenames and available folder names. A provider may hide the folder. Unusual names can slip through or hide real music. OPUS, AMR and AWB extensions are always skipped. Device scanning also skips files marked as alarms, podcasts, ringtones or notifications. Nothing is deleted. Start a track after changing filters to rebuild the active queue.

Select **MP3, M4A, AAC, FLAC, Hi-Res FLAC, WAV, OGG or Other** and tap **Apply**. For only high-resolution tracks, enable **Hi-Res FLAC** alone. Choosing a filter changes which tracks you see. The player reads the original file, so there is no automatic switch to a lower bitrate when the network slows down.

## Cache and privacy

- Scanned device tracks play directly. The optional 256 MiB cache keeps recently used data from picker and Drive files and evicts the least recently used data first. The player targets 7.5–30 seconds ahead and 5 seconds behind in its playback buffer.
- Use **Menu → Keep recently played audio** to change caching for subsequent loads. Stop playback and use **Clear cache** to free the space. A provider can maintain a separate cache. Keep a local copy for dependable offline playback.
- Android music access is used for scanning. The system picker can grant read access just to selected documents. Network access supports cloud playback. A foreground media service and wake lock support playback with the screen off.
- Your display name, favourites, history, wallpaper copy and file links stay on the device. Direct Drive links also store the account email, folder ID and index locally. No developer server or analytics service is involved. Google and the selected document provider handle their own account and network activity.

## Troubleshooting

| Symptom | Try this |
| --- | --- |
| Google sign-in failed | Use **Choose files**. For direct links, check API enablement, OAuth package and signing SHA-1, consent and test account below. |
| A track is missing | Reset Music filters, check recording exclusions and rescan or sync. Verify the provider still grants access. |
| Playback stalls | Check the network, then use Retry to bypass the app cache on the next open. Large FLAC files require sustained bandwidth. |
| The timer advances but there is no sound | Test a local MP3 on the phone speaker. Check media volume and output routing before reconnecting a DAC or Bluetooth device. |
| Android rejects an update | Check the signing key. A locally built APK may need a different application ID. Uninstalling removes saved links and favourites. |

## Build from source

Open the **DeathPlayer** directory (the one containing settings.gradle) in Android Studio. Allow Gradle sync with the embedded JDK and SDK Platform 35, then run **app** on an emulator or test phone. From a terminal with the Android SDK configured, use `sh gradlew :app:assembleDebug`. This project uses AGP 9.1.1 with built-in Kotlin, the Compose compiler plugin 2.2.10 and Gradle 9.3.1. Local music and the Android document picker work without cloud configuration. Direct Drive access requires the OAuth setup below.

The accompanying test APK was compiled with the Kotlin compiler and Android SDK tools directly. The Gradle build has not been independently verified. The preview APK and Gradle build use different Drive authorization implementations. Its local test signing certificate differs from Android Studio's default debug certificate. If changing signing keys, remove the preview first or use a different debug application ID. Uninstalling will clear the preview's favourites and file links.

On macOS or Linux, from the extracted project root with JDK 17 or a compatible Android Studio JDK and the Android SDK configured, run

```sh
sh gradlew :app:assembleDebug
```

On Windows use `gradlew.bat :app:assembleDebug`. The output is `app/build/outputs/apk/debug/app-debug.apk`.

### Configure direct Drive access

For direct folder access use a Google Cloud project you control. The project does not contain registered Google credentials. The source uses Google Identity AuthorizationClient. The SDK-only preview APK uses Android AccountManager with the system Google authenticator because the Google Identity dependency was unavailable offline. Some devices or accounts may decline this flow even after registration. Direct sign-in was tested on the preview APK with an authorised tester. The Gradle authorization path still needs device testing. Prefer the Android Studio build for Identity testing.

1. Open [Google Cloud](https://console.cloud.google.com/), choose a project and enable the Google Drive API.
2. Configure Google Auth Platform branding, audience and data access. For an external app in Testing add your Google address under Test users. Request only the restricted scope `https://www.googleapis.com/auth/drive.readonly`. This permits reading all accessible files in the account even though this player indexes only the folder you select. Consider a dedicated test account. Public distribution may require Google verification.
3. Create an Android OAuth client with package `dev.death.audio` and the SHA-1 of the certificate for the installed build. For this preview APK use `B0:54:1E:A4:80:18:CA:5F:6F:74:CD:7E:23:93:60:11:D1:5C:AB:F7`. For a Gradle build run `sh gradlew :app:signingReport` and register the debug variant separately. Keep private keys and secrets out of the app.
4. Menu → Link Drive folder → paste a private Drive folder URL or ID → Choose account. Select the test Google account and review consent. Repeat to link another account or folder. Use Sync to refresh. Verify the Drive tab, seek and restart. Keep your folder private.
5. Remove unlinks the local index and clears its playback cache. To revoke the account grant, visit [Google Account connections](https://myaccount.google.com/connections). Files stay on Drive.

The client requests folder metadata and paginated subfolder listings over HTTPS and streams audio with byte ranges from Drive API v3. Access tokens are held in app memory and the Google provider can cache credentials. Picker and direct Drive playback share the optional 256 MiB disk cache. The Menu refreshes the cache meter every two seconds and the player commits audio in 2 MiB fragments or when a load ends. The meter only counts committed audio in this app. A successful offline test alone does not prove a song is fully cached. Disable caching and clear it in Menu to remove cached audio. Google document providers can keep their own cache. Playback and decoding depend on the device.

See [Android authorization](https://developer.android.com/identity/authorization), [Drive scopes](https://developers.google.com/workspace/drive/api/guides/api-specific-auth), [Android client registration](https://developers.google.com/workspace/guides/create-credentials).

## Testing and contributions

Run `sh checks/run.sh` with a JDK and Kotlin CLI on PATH, or set `KOTLINC` to the compiler executable. The 72 checks cover folder URLs, pagination, sorting, failure isolation, cancellation, scan rules, format filtering, Drive messages and cache labels using synthetic data. They do not test audio output or real Google sign-in.

<details>
<summary>Phone and emulator test checklist</summary>

1. Deny broad access and choose a personal audio file. Reopen the app to check the persisted link.
2. Scan a folder of device music via MediaStore. Search, favourite a track, change filters and check the queue.
3. Check playback, seeking, pause, skip, shuffle, repeat, headset disconnect, screen lock, and notification controls with MP3, AAC/M4A, FLAC and PCM WAV.
4. Select a Drive file if available. Test provider access after restart and with no connection. Check cache usage, disable it, and clear it after playback.
5. Remove a linked track and confirm the original remains in its source. Test linking, refreshing and removing a folder with a provider that supports the Android folder picker.

</details>

Fork the project and open a pull request with a short description, test results and screenshots for UI changes. To report a bug, include Android version, app version, source, format and steps to reproduce. Remove account details, folder links and private filenames. Never share signing keys, tokens or music files in issues.

## Credits and license

Built by **[Yashraj Singh](https://github.com/itsyashraj32)**. For the love of music, for the community.

Use, modify and share the project under the [MIT License](LICENSE). Keep the copyright and permission notice in copies or substantial portions. A link back to the project is always appreciated. See [third-party notices](NOTICE.md) for dependencies and screenshot artwork.
