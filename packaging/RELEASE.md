# Crate releases

## Microsoft Store

Each successful [Windows CI](https://github.com/mathesh-gdev/crate/actions/workflows/crate-windows.yml) release build on main produces a separate `Crate-Store-x64` artifact. Extract the ZIP and upload its unsigned MSIX to the **Crate Files** submission in Partner Center. No Store credentials are used by CI.

The manifest uses YoZi Interactive's [Crate Files](https://apps.microsoft.com/detail/9NW2959C5LGT) identity. The expected package family is `YoZiInteractive.CrateFiles_35hv5e6dpx3wj`.

CI maps workspace version `1.3.0-beta.1` to `1.3.0.0`. Prerelease suffixes do not distinguish Store submissions. For a subsequent submission, run Windows CI on main with a higher `store_version` such as `1.3.1.0`. Check the latest submitted version before uploading. The override applies only to that run.

Review the restricted capabilities with Partner Center before submission. Crate runs a full-trust desktop file manager, uses a helper for elevated file operations and writes shell integration settings outside package virtualization. Check the alias, startup task and helper behavior on Windows 11 during certification testing.

## GitHub Releases

Increase the workspace package version in the root Cargo.toml and update Cargo.lock in the same push to main. CI compares the versions before and after the entire push using SemVer. After tests, release compilation and Store packaging succeed, it publishes the tested commit as a GitHub release with a v-prefixed tag, generated notes, the portable ZIP and a SHA-256 checksum.

For example, moving from 1.3.0-beta.1 to 1.3.0-beta.2 creates a prerelease. Moving to 1.3.0 creates a stable release. Unchanged versions, downgrades, existing tags, manual runs and pull requests skip publication. Retry a failed version push from its original workflow run. The Store MSIX and Android debug APK stay out of the public assets.
