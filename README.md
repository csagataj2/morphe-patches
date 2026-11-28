# 🧩 Vadi's Morphe Patches

Unofficial [Morphe](https://morphe.software) patches for Android apps, focused on
security, privacy and usability.

## ❓ About

This repository contains patches for:

- **MobilKincstár** (`hu.dorsum.clavis.kincstar.mobile`) — root, tamper, screenshot,
  SSL pinning and keyboard detection bypasses.
- **Rivo** (`com.grinch.rivo4`) — ad removal, Pro unlocking and analytics removal.

These patches are unofficial and are not affiliated with the app developers.

### How to use these patches

Add this source to Morphe:

https://morphe.software/add-source?github=csagataj2/morphe-patches

Stable releases are published from `main`. Pre-releases are published from `dev`;
enable the pre-release channel in Morphe to receive them.

## 🩹 Patches list

<!-- PATCHES_START EXPANDED -->
<!-- PATCHES_END -->

## 🛠️ Building locally

The development environment is Docker based, so the host only needs Docker,
Git and `bash`.

```bash
cp .env.example .env
# Add a GitHub token with repo, workflow and read:packages scopes to .env.
./scripts/build-image
./scripts/build
```

The patch bundle is written to `patches/build/libs/patches-*.mpp`.

See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) for the full workflow, including
Wi-Fi ADB testing, creating patches and publishing releases.

## 📜 License

Vadi Patches are licensed under the [GNU General Public License v3.0](LICENSE).
