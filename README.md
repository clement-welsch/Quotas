# Quotas

Free, ad-free Android app and widgets for your Codex quotas. Quotas is independent and is not affiliated with OpenAI. This release covers Codex only.

**[Download Quotas 1.4.0](https://github.com/clement-welsch/Quotas/releases/tag/v1.4.0)** · Android 10+ · ARM64 · Codex only

<p align="center">
  <a href="docs/assets/quotas-1.4-overview.png"><img src="docs/assets/quotas-1.4-overview.png" alt="Quotas home view and full-screen Codex dashboard with 5-hour and weekly quota gauges and a 24-hour chart, shown with sample values." width="540"></a>
</p>

The preview shows the app with demonstration data.

## Install

Get the signed APK and its SHA-256 from the [v1.4.0 GitHub release](https://github.com/clement-welsch/Quotas/releases/tag/v1.4.0). Quotas requires Android 10 or later and an ARM64 device. This release is distributed through GitHub Releases, not Google Play.

If upgrading from a build signed with the same certificate, install the update without uninstalling. A separately signed test APK cannot replace the production app. Android may ask you to allow installation from the app that opened the file.

## Use

1. Open Quotas and connect your ChatGPT account. Complete the device-code sign-in in OpenAI’s browser page; never share the code.
2. Add a Codex home-screen widget, or use the app dashboard. The demo uses fictional values and needs no account.
3. Use Refresh to request a new reading. Offline, the app shows the last successful time. Android may delay background refreshes and optional alerts.

The app includes a full-screen dashboard, local quota history, configurable thresholds and optional notifications. The Samsung lock-screen widget requires compatible Samsung software and LockStar. Always On Display is not guaranteed. Codex access and service limits depend on your own account.

## Build from source

See the environment variables at the top of [build.sh](build.sh) for the Android SDK, build tools, pinned Codex engine and release-build prerequisites. [The isolated local test builder](release/build-quotas-test.sh) uses a separate package and signature by default. It requires Java, Python 3 for the Codex-only profile, Git and the shell tooling it checks at startup. Set `QUOTAS_PROVIDER_PROFILE=codex-only` for the public feature profile. Never use your production signing credentials for local tests.

## Privacy and licensing

[Privacy notice (English)](docs/privacy.md) · [Confidentialité (français)](docs/privacy.fr.md)

Quotas source is available under [Apache-2.0](LICENSE). Third-party components retain their own notices and terms; see [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md). The engine’s license is separate from the services it connects to.
