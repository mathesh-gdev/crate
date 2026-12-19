<p align="center">
  <img src="assets/branding/crate-logo.png" alt="Crate" width="96" />
</p>

<h1 align="center">Crate</h1>

<p align="center">
  <strong>Dual-platform GPU file explorer for Windows 11 and Android</strong><br>
  Built on Rust, GPUI, Jetpack Compose, QUIC LAN transfers, and multi-stream HTTP downloads.
</p>

<p align="center">
  <a href="https://github.com/mathesh-gdev/crate/actions/workflows/crate-windows.yml">
    <img src="https://github.com/mathesh-gdev/crate/actions/workflows/crate-windows.yml/badge.svg" alt="Windows Build" />
  </a>
  <a href="https://github.com/mathesh-gdev/crate/actions/workflows/crate-android.yml">
    <img src="https://github.com/mathesh-gdev/crate/actions/workflows/crate-android.yml/badge.svg" alt="Android Build" />
  </a>
  <img src="https://img.shields.io/badge/Windows_11-x64-EA580C?style=flat&logo=windows11&logoColor=white" alt="Windows 11 x64" />
  <img src="https://img.shields.io/badge/Android-arm64--v8a-EA580C?style=flat&logo=android&logoColor=white" alt="Android arm64" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-18181B" alt="MIT License" />
  </a>
</p>

---

## Windows 11 Features (`crate.exe`)

- **GPU-Accelerated Explorer UI**: Tabs, dual panes, instant directory navigation, and DirectLook (`Space`) without WebView overhead.
- **Command-First Navigation**:
  - **Command Palette (`Ctrl+K`)**: Fuzzy search across pinned/recent paths, saved workspaces, custom templates, view toggles, and file tools.
  - **Saved Workspaces**: Save and restore multi-tab, dual-pane session presets in `%LocalAppData%\Crate\workspaces.json`.
  - **Instant Filter (`/`)**: Inline live directory filter supporting substring, glob (`*.rs`), and regex (`/pattern/`) matching.
  - **Git-Aware Path Bar & Dev Pills**: Detects `.git`, `Cargo.toml`, and `package.json` roots with live branch + dirty count and one-click **Open in Terminal**, **Open in Editor**, and **Copy Path (Windows / POSIX)**.
  - **Build Cache Scanner & Size Bars**: Subtle proportional folder size bars plus parallel scanning for heavy regenerable caches (`target/`, `node_modules/`, `.venv/`, `__pycache__`) with one-click cleanup.
- **Inbuilt PowerToys File Utilities**:
  - **File Locksmith (`Check Locks`)**: Windows Restart Manager lock detector with process path, PID, and **End Process & Retry**.
  - **PowerRename (`Ctrl+Shift+R`)**: Native `regex` batch renamer with `$1`/`$2` capture groups, `{001}`/`{n:03}` counters, live preview, and duplicate collision checks.
  - **Image Resizer & Batch Converter**: Aspect-locked resize presets and batch conversion across `WebP`, `PNG`, `JPEG`, `AVIF`, and `JXL`.
  - **Native Preview Add-ons**: Vector `.svg`, formatted `.md` Markdown, syntax-highlighted source code, and **Text Extractor (Quick OCR)** via `Windows.Media.Ocr`.
  - **New+ Custom Templates**: Drop reusable files or folder trees into `%AppData%\Crate\Templates`.
- **8-Stream Segmented Download Accelerator (`rf-download`)**: Press `Ctrl+V` on any URL in an open folder to download into `.cratepart` segments with dynamic work stealing, resume via `If-Range`, `SHA-256`/`BLAKE3` verification, and optional auto-extraction.
- **Ferry LAN Share (`rf-nearby`)**: Discover peers over `_crate._udp.local.` mDNS and send files/folders over encrypted QUIC streams.

## Android Features (`Crate-Android.apk`)

- **Dual-Pane Material 3 Explorer**: Side-by-side dual panes on tablets/landscape, swipeable dual panes on phones, multi-tabs, and one-tap Copy/Move to Other Pane.
- **ZArchiver-Style Archive Navigation**: Powered natively by Rust `rf-archive` over UniFFI (`librf_android_bridge.so`) to browse, extract, and create `.zip`, `.7z`, `.rar`, `.tar`, and `.iso` archives directly as folders.
- **Android Storage & `Android/data` Access**: Internal storage, SD card / USB OTG volume detection, and Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) flow for `Android/data` and `Android/obb`.
- **Network & APK Tools**: Built-in SMB2/3 client, SFTP client, local Wi-Fi HTTP/FTP server toggle, and `.apk` / `.apks` / `.xapk` inspector & installer.
- **Seamless Windows <-> Android Transfers**: Discover Crate Windows over `_crate._udp.local.`, receive Android Share Sheet intents (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`), and accelerate HTTP downloads on mobile with `rf-download`.

## Downloading Builds

Find published Windows 11 x64 builds on [GitHub Releases](https://github.com/mathesh-gdev/crate/releases). Extract the entire portable ZIP before running `crate.exe`. See [release instructions](packaging/RELEASE.md) for Microsoft Store packaging and automatic GitHub releases.

Development builds are available from GitHub Actions. The Android APK is a debug build.

- **Windows (`crate.exe`)**: Open the latest green run in [Crate Windows CI](https://github.com/mathesh-gdev/crate/actions/workflows/crate-windows.yml) and download the `Crate-Windows-x64` artifact.
- **Android (`Crate-Android.apk`)**: Open the latest green run in [Crate Android CI](https://github.com/mathesh-gdev/crate/actions/workflows/crate-android.yml) and download the `Crate-Android-arm64` artifact.

## License

MIT License. Based on [`mathesh-gdev/crate`](https://github.com/mathesh-gdev/crate) with additional Crate copyright and modifications in [LICENSE](LICENSE).
