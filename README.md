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
- [`:app/webApp`](./app/webApp) is the web entry point (Kotlin/Wasm), deployed to
  Cloudflare Workers on every push to `main`.
- [`:app/desktopApp`](./app/desktopApp) is the desktop entry point (Compose for
  Desktop, bundled runtime, no Java needed for users).
- [`iosApp`](./iosApp) is the iOS entry point: a small SwiftUI host embedding the
  shared Compose `UIViewController`; the shared module builds `iosArm64` /
  `iosSimulatorArm64` static frameworks (`shared.framework`).

## Building and running

- Android app: `./gradlew :app:androidApp:assembleDebug` (or open in Android Studio and run)
- Web app: `./gradlew :app:webApp:wasmJsBrowserDevelopmentRun`, or the deployed
  build at <https://dayline.blakeisfruity.workers.dev/>
- Desktop app: `./gradlew :app:desktopApp:run` to run, or
  `:app:desktopApp:packageReleaseDeb` / `packageReleaseAppImage` /
  `packageReleaseExe` / `packageReleaseMsi` / `packageReleaseDmg` /
  `packageReleaseRpm` for installers (each format only builds on its own OS;
  releases attach all of them to the GitHub Release)
- iOS app: open `iosApp/Dayline.xcodeproj` in Xcode and run on an iPhone
  simulator/device (its build phase runs
  `./gradlew :app:shared:embedAndSignAppleFrameworkForXcode`), or regenerate the
  project from `iosApp/project.yml` with XcodeGen. On this Linux machine the
  x86Sim Apple toolchain builds and runs it too
  (`x86sim dev run iosApp --phone "iPhone 17" --start`).
  The iOS app shares the full UI, uses WKWebView for portal sign-in and stores
  saved logins in the Keychain. Local reminders for upcoming tasks and the next
  class are scheduled with `UNUserNotificationCenter` (the Reminders setting
  works on iOS), and `BGAppRefreshTask` refreshes each saved portal login in the
  background. CI publishes an unsigned `.ipa` for sideloading (AltStore,
  Sideloadly) plus an unsigned simulator `.app` zip; a directly installable
  signed IPA/App Store build needs Apple signing credentials.
- All unit tests: `./gradlew :core:jvmTest`

## Web build limits

The web build is hosted by a small Cloudflare Worker (`worker/`), which also
proxies portal fetches server-side, since the portal sends no
`Access-Control-Allow-Origin` header and browsers cannot read cross-origin
responses. The proxy is strictly allowlisted to the endpoints Dayline calls
and stores nothing: cookies and credentials exist only in flight.

What that buys on the web:

- **Public notices work without signing in** (the RSS feed, via the proxy),
  and onboarding detects any `school.kiwi` school correctly.
- **Classic KAMAR schools**: username/password sign-in works, because the
  proxy forwards the logon.
- **school.kiwi accounts**: the login itself is Turnstile-gated and cannot run
  cross-origin, so the web app asks you to sign in at the portal in this
  browser and paste the `sk`/`skcsrf` session cookies. Those cookies are full
  session credentials, kept only in the tab's memory and sent through the
  proxy. Only paste them into a deployment you trust, or deploy your own
  worker (below). The optional [Cookie Helper extension](extension/README.md)
  copies both cookies with one click (the portal sets them `HttpOnly`, which
  page JavaScript cannot read; extensions can), and the dialog splits a
  combined paste into its two boxes automatically.
- Tasks, settings, and export/import work fully; sessions are not persisted
  across reloads on the web (no keystore in a browser).

Deploy your own worker (serves the app and the proxy from one URL):

```sh
./gradlew :app:webApp:wasmJsBrowserProductionWebpack :app:webApp:wasmJsBrowserDistribution
# Workers assets cap files at 5 MiB; the wasm binaries exceed that raw.
# Store them gzipped as .wasm.gz: the Worker decompresses them on request and
# serves identity bytes (pass-through Content-Encoding: gzip did not work for
# instantiateStreaming in Chromium).
(cd app/webApp/build/dist/wasmJs/productionExecutable && for f in *.wasm; do gzip -c "$f" > "$f.gz" && rm "$f"; done)
npx wrangler login   # once
npx wrangler deploy
```

CI can deploy too: add `CLOUDFLARE_API_TOKEN` as a repository secret and the
`cloudflare` workflow deploys on every push to `main`.

## Releasing

Tag a version (`v1.2.3`) and push the tag. CI runs the tests, builds one signed
release APK (the only Android artifact attached — download and install it
straight from the GitHub Release; no Play Store or `.aab`), builds the iOS
app and attaches an unsigned `.ipa` (re-sign with AltStore/Sideloadly, or with
your own Apple developer certificate for direct install), and runs the desktop
matrix to build `.exe`/`.msi`, `.dmg`, `.deb`/`.rpm`/`.AppImage` and attach all
of them to the same Release version-stamped.

Release signing uses the project keystore (`keystore/keystore.properties`,
gitignored). The same files are stored as `KEYSTORE_BASE64` and
`KEYSTORE_PROPERTIES` repository secrets so CI signs with the same key.

The desktop app signs in to the portal in an embedded Chromium (JCEF) window;
its CEF natives are extracted at packaging time and shipped under `lib/app/cef`.
Saved portal sessions on desktop are stored AES-GCM-encrypted under
`~/.dayline/` so they survive restarts.

## Licence

MIT. See [LICENSE](LICENSE). Contributions are accepted under the same terms.

## Development status

Phases 0-5 done: Android app, limited web companion via Cloudflare Worker,
desktop app for Windows/macOS/Linux with a Chromium portal login, and an iOS app
(SwiftUI host + shared Compose framework, WKWebView portal login, Keychain
session storage, local reminders and background session refresh). Phase 6's
second provider still needs a real test school/account. See
[ROADMAP.md](ROADMAP.md) for what ships next.
