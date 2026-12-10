# Dayline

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
- [`:app/webApp`](./app/webApp) is the web entry point (Kotlin/Wasm, with a JS target
  available).

## Building and running

- Android app: `./gradlew :app:androidApp:assembleDebug` (or open in Android Studio and run)
- Web app (Wasm): `./gradlew :app:webApp:wasmJsBrowserDevelopmentRun`
- All unit tests: `./gradlew :core:jvmTest`

## Development status

Phases 0-2 (shell, onboarding, live authenticated school.kiwi data) done; Phase 3
(depth) and Phase 4 (tasks, reminders, data export) shipped. See [ROADMAP.md](ROADMAP.md)
for what ships next.
