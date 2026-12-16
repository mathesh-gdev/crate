# Crate Agent Rules

Crate is a dual-platform file explorer monorepo targeting **Windows 11 (`crate.exe`, `x86_64-pc-windows-msvc`)** and **Android (`Crate-Android.apk`, `aarch64-linux-android`)** exclusively (forked from `gelenmedya/rustyfiles`, MIT License).

## Non-Negotiable Rules

1. **Windows 11 + Android Only:** Crate targets Windows 11 and Android exclusively. Never write `#[cfg(target_os = "macos")]`, AppKit, Swift, `.dmg`, or desktop Linux (`rf-linux`) compatibility layers. Shared crates (`rf-archive`, `rf-nearby`, `rf-download`) may use `#[cfg(not(windows))]` / `#[cfg(target_os = "android")]` solely for Android NDK compatibility.
2. **Zero Local Builds or SDK Downloads:** NEVER run `cargo`, `rustc`, `rustup`, `gradle`, `./gradlew`, `sdkmanager`, or `adb` locally on this machine. Never download crates locally or generate `target/` or `.gradle/` directories.
3. **Cloud-Only Compilation:** Verify edits via static code analysis, `git status`, and `git diff`, then push to GitHub Actions (`.github/workflows/crate-windows.yml` on `windows-latest` and `.github/workflows/crate-android.yml` on `ubuntu-latest`) to compile, test, and build artifacts.
4. **Architecture & Isolation:** Keep Windows Registry paths (`Software\Crate`), AppUserModelID, `%LocalAppData%\Crate`, `%AppData%\Crate`, MSIX metadata, and Android package ID (`com.crate.explorer`) isolated from upstream `rustyfiles`, while keeping internal Rust crate import paths (`rf_core`, `rf_win`, `rf_archive`, etc.) intact unless intentionally refactored.
5. **UI Thread Discipline:** Never block the GPUI interface thread (Windows) or Compose main thread (Android) with disk, shell, or network I/O; run blocking work on background executors/dispatchers.
