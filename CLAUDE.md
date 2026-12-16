# Crate Agent Rules

Crate (`crate.exe`) is a strictly Windows 11 (`x86_64-pc-windows-msvc`) fork of `gelenmedya/rustyfiles` (MIT License).

## Non-Negotiable Rules

1. **Windows 11 Only:** Crate is strictly a Windows 11 application (`crate.exe`). Never write `#[cfg(target_os = "macos")]`, `#[cfg(target_os = "linux")]`, or `#[cfg(unix)]` code, and never add macOS, AppKit, Swift, or Unix compatibility layers.
2. **Zero Local Rust Builds:** NEVER run `cargo`, `rustc`, or `rustup` locally on this machine. Never download crates locally or generate a `target/` directory.
3. **Cloud-Only Compilation:** Verify edits via static code analysis and `git diff`, then push to GitHub Actions (`.github/workflows/crate-windows.yml` on `windows-latest`) to compile, run `cargo check`, run `cargo test`, and produce `crate.exe`.
4. **Architecture & Isolation:** Keep Windows Registry paths (`Software\Crate`), AppUserModelID, `%LocalAppData%\Crate`, and MSIX metadata isolated from upstream `rustyfiles`, while keeping internal Rust crate import paths (`rf_core`, `rf_win`, `rf_archive`, etc.) intact unless intentionally refactored.
5. **UI Thread Discipline:** Never block the GPUI interface thread with disk, shell, or network I/O; run blocking work on background executors.
