Cramdex searches your own lecture PDFs during an exam, without internet: normal search with synonyms, passage search,
and (after a one-time model download in Settings) meaning search with a page check and short written answers.
Everything stays on your device. The macOS version is a separate pre-release (not tested).

## Which file?

| System | File | Notes |
|---|---|---|
| Android 13 or newer (arm64 tablet) | `Cramdex-…-android.apk` | Allow installing from this source when Android asks. |
| Windows 10/11, 64-bit | `Cramdex-…-windows-x64.msi` | Installs for your user, no administrator rights. The file is not signed: in the blue SmartScreen window choose **More info → Run anyway**. |
| Ubuntu, Debian, Mint | `Cramdex-…-linux-amd64.deb` | `sudo apt install ./Cramdex-…-linux-amd64.deb`, then start Cramdex from the app overview. |
| Other Linux (x86_64) | `Cramdex-…-linux-x86_64.AppImage` | `chmod +x Cramdex-…AppImage`, then run it. |

`SHA256SUMS.txt` holds the checksums of all files.

## Good to know

- **Engines 3 and 4** need two models (about 165 MB and 2.5 GB), downloaded once in Settings. Engines 1 and 2 need nothing.
- **On a PC** the models use the graphics card (Vulkan on Linux, DirectX 12 on Windows; AMD, NVIDIA or Intel) and
  switch to the processor if that does not work. 8 GB of RAM or more is recommended.
- **Your data** is in `%LOCALAPPDATA%\Cramdex` (Windows) or `~/.local/share/Cramdex` (Linux).
- **Android:** the APK is signed with the release key. A development version installed from Android Studio uses
  another key and must be uninstalled first (this deletes its projects).

The changes are listed in [CHANGELOG.md](../blob/main/CHANGELOG.md).
