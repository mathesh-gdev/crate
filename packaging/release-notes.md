## Windows 11 x64

Download the portable ZIP and extract the entire folder. Keep the helper programs and DLL beside `crate.exe`, then launch `crate.exe`. This build is unsigned.

Press **Ctrl+K** for the command palette, **Space** for DirectLook previews, or **Ctrl+Shift+R** to rename multiple files.

To verify the download, run `Get-FileHash .\Crate-*-Windows-x64.zip -Algorithm SHA256` in PowerShell and compare the result with `SHA256SUMS.txt`.
