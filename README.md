# Dayline

[![Build](https://github.com/blazebsc/Dayline/actions/workflows/build.yml/badge.svg)](https://github.com/blazebsc/Dayline/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/blazebsc/Dayline)](https://github.com/blazebsc/Dayline/releases/latest)
[![Licence: MIT](https://img.shields.io/badge/Licence-MIT-blue.svg)](LICENSE)

An independent, open-source frontend for school portals, starting with KAMAR and
`school.kiwi` schools. Local-first, no accounts, no analytics.

See [PRODUCT_SPEC.md](PRODUCT_SPEC.md), [ARCHITECTURE.md](ARCHITECTURE.md) and
[ROADMAP.md](ROADMAP.md).

## Modules

- [`:core`](./core/src) is shared and UI-free: domain models, the provider SPI, the KAMAR
  web-services client, the public-feeds provider, storage and secure storage.
- [`:app/shared`](./app/shared/src) is the shared Compose Multiplatform UI: theme, shell,
  navigation, onboarding, screens.
- [`:app/androidApp`](./app/androidApp) is the Android entry point.

## Building and running

- Android app: `./gradlew :app:androidApp:assembleDebug` (or open in Android Studio and run)
- All unit tests: `./gradlew :core:jvmTest`

## Releasing

Tag a version (`v1.2.3`) and push the tag: CI runs the tests, builds debug and
release APKs plus the Play bundle, and attaches them to a GitHub Release with
that version stamped in. Release builds sign locally through
`keystore/keystore.properties` (gitignored); in CI, add `KEYSTORE_BASE64` and
`KEYSTORE_PROPERTIES` secrets to sign there too. Without secrets the release
APK is unsigned and the attached debug APK is the installable one.

## Licence

MIT. See [LICENSE](LICENSE). Contributions are accepted under the same terms.

## Development status

Phases 0-2 (shell, onboarding, live authenticated school.kiwi data) done; Phase 3
(depth) and Phase 4 (tasks, reminders, data export) shipped. See [ROADMAP.md](ROADMAP.md)
for what ships next.
