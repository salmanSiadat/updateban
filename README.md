# ReleaseWatch · آپدیت‌بان

A bilingual Persian/English Android app for tracking releases from public GitHub repositories. It shows confirmed updates first and hands installation to Android only when you tap Install.

[فارسی](README.fa.md) · [Build and release](docs/RELEASE.md) · [MIT](LICENSE)

## What it does

- Switch between Persian (RTL) and English (LTR) in **Settings → Language**. The language is stored on the device and does not change your watchlist. Android-owned screens follow device settings.
- Choose **Follow device**, **Light**, or **Dark** in **Settings → Theme**. The app keeps the chosen theme independently of language and watchlists.
- Follow public repositories and optionally link them to installed Android apps.
- See stable releases and opt in to prereleases as a separate channel.
- Prefer the selected Android architecture, falling back only to a labelled Universal APK; supported architectures are taken from the device in automatic mode.
- Download a selected APK inside the app with progress and cancellation. The app only follows allowed HTTPS GitHub asset hosts and holds completed APKs in a private temporary cache. When an installed app is visible, the package identity, current signer set and version code are compared before Android handles final installation. An APK not matched to an installed app is labelled accordingly. There is no silent installation or self-update.
- Export/import the watch list as JSON through Android’s document picker. The same light/dark style covers updates, repository management, settings, app selection and downloads.

## Installation

The repository contains source code. For an official install, use a maintainer-published APK from this repository's **Releases** after a signed release is available. Do not treat development builds as official. Keep Play Protect enabled; signing and publishing on GitHub alone do not guarantee its approval.

Android 8.0 or later is supported by the build. See [the release checklist](docs/RELEASE.md) for signing, migration, and testing.

## Privacy

The watch list, installed app comparisons and preferences are stored locally. Requests go to GitHub for public repositories that you follow or explicitly search for. Repository suggestions send search terms for the selected app, not the full list of apps on your phone. The app includes no accounts, analytics SDK, or service of its own. JSON exports contain watch entries in readable form; keep them private if their contents are private.

## Contributing

Issues and focused pull requests are welcome. Use dummy data or redact screenshots: do not post API tokens, signing keys, private repository information or personal watch-list exports. Use [the test and build instructions](docs/RELEASE.md). The current command-line suite checks version ordering, architecture selection, list backup, filters and repository changes.

## License

ReleaseWatch is distributed under the [MIT License](LICENSE).
