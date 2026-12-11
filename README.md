# TSPS Offline Android — standalone integration kit v0.2

**Source kit, not an installable APK.** Intended for single-device, single-player offline use, with the real TSPS server, compiled WebGL client and matching game cache included in one ARM64 Android APK. Upstream branch: [Bandit-HaxUnit/tsps — fix/phone-hud-stutter](https://github.com/Bandit-HaxUnit/tsps/tree/fix/phone-hud-stutter); observed cache target: `osrs-242_2026-11-03`. The build clones the current branch head into a temporary checkout and records its commit. No upstream repository changes are made.

## Architecture

- Android WebView runs the original mobile UI, landscape and hardware accelerated, with `?mobile=1`.
- Android loopback asset server at `http://127.0.0.1:17864` serves the compiled client, workers and extracted cache, with byte-range and cross-origin isolation headers. There is only one cache copy in the APK payload (the extracted copy is shared by both game server and client).
- An Android service in the separate `:world` app process starts embedded Android-native Node via JNI. A normal game WebSocket listener binds to `127.0.0.1:43594`, not the LAN. The client opens after the game server's session-specific readiness endpoint responds.
- The world is extracted into the app's private files directory on first launch; the original server's persistence files remain there across launches. Back → Save and exit requests the original graceful server shutdown, waits for its persistence confirmation and closes the game.
- The offline patch disables the native WebRTC relay and remote-world configuration, prevents missing caches from being downloaded, disables browser service worker and last-server restoration. The bootstrap disables optional bridge auto-start, AI bots and remote registration; it rejects ordinary external fetch and TCP connections. WebView blocks ordinary remote HTTP requests and uses a loopback-only connect-src policy. These are compatibility/privacy guardrails, not a comprehensive network sandbox.
- Optional online world discovery, Java Quest Helper sidecar and AI/player bots are not supported in this build. The upstream project's own gameplay coverage still applies; no new quests or gameplay content are invented. Features that depend on remote services may be unavailable.

## Requirements before building

A networked Linux build machine (or GitHub Actions), Git, Bash, Python 3, Node 22.16+, JDK 17, Gradle 8.9, Android SDK platform/build-tools 35, NDK 27.2.12479018 and CMake 3.22.1. Several GB of disk and RAM are needed. Android device: ARM64, Android 8+ with current WebView and working WebGL2. A 6–8 GB RAM phone is a reasonable starting point for testing, not a measured minimum. The APK, extracted data and saves consume storage separately.

**Embedded runtime:** supply an independently reviewed Android/Bionic `libnode.so` SDK ZIP for `arm64-v8a` with Node >=22.16, the `node::Start(int,char**)` symbol, working worker threads and `node:sqlite`. The upstream `nodejs-mobile` project currently publishes an older 18.20.4 build; that does not meet TSPS requirements. A candidate newer third-party full SDK is [fogtape/nodejs-mobile releases](https://github.com/fogtape/nodejs-mobile/releases) (the full, non-lite Node 24 release is the relevant candidate; lite omits SQLite). Its compatibility and provenance have NOT been independently validated for TSPS. Review the source and publisher checksum/signature before using it; do not use an untrusted binary. An ordinary Linux Node executable is not an Android runtime. The SDK installer checks the archive SHA-256 and ELF architecture; it does not attest safety or verify all required runtime features. A compatible C++ runtime and 16 KB page alignment are needed on newer phones.

## Build on Linux

```bash
export ANDROID_HOME=/path/to/android-sdk
export TSPS_NODE_SDK_ZIP=/absolute/path/to/reviewed-android-node-sdk.zip
export TSPS_NODE_SDK_SHA256=YOUR_VERIFIED_64_HEX_DIGIT_SHA256
bash build.sh
```

The build runs the original repository setup and cache downloader on the build machine, compiles the server/client, packages tracked data and plugins plus production dependencies, strips desktop native addons, stages the Android native runtime, and assembles a debug APK. If the branch is private, authenticate Git on the build machine; alternatively set `TSPS_REPO_DIR` to a local clone containing the named branch. The kit does not modify that clone. Building requires network access; the intended installed game does not. You must have permission to use and distribute the cache/game assets; do not publish them publicly without permission.

Expected files on successful build:

- `output/tsps-offline.apk` — the all-in-one, debug-signed ARM64 APK.
- `output/build-info.txt` — actual commit, cache target and SDK checksum.

## Build with GitHub Actions

Extract the kit, put its contents (including `.github`) at the root of a separate private GitHub repository, and push. In Actions, open **TSPS offline Android build**, choose **Run workflow**, enter a reviewed SDK ZIP HTTPS URL and its independently verified SHA-256. Download `tsps-offline-apk` from the successful run's artifacts. Private upstream access needs additional authenticated Git configuration. Use a trusted private repository; the resulting APK includes game assets. No workflow run or APK has been produced by this chat.

## Device test / acceptance checklist

1. Install the generated debug APK on an ARM64 test phone. Enable airplane mode before first launch. Do not install Termux or use a PC-hosted server.
2. Launch and allow extraction and server startup. Confirm the client opens without network access and lists Offline World.
3. Create a local character; log in, walk, turn camera, fight, open inventory and bank, use chat keyboard, and check mobile HUD performance.
4. Change inventory/position, use Android Back → Save and exit. Relaunch in airplane mode and log into the same character. Check saved position, XP, bank and items.
5. Monitor memory, startup time, game tick performance and thermal behavior. Test screen rotation, interruption, force-stop and relaunch. Forced termination may lose the most recent unsaved progress; background play is not supported/verified.
6. Check logs with Android Studio/logcat and the private `files/world/logs/server.log` (debug builds permit `adb shell run-as app.tsps.mobile ...`). Check runtime error status `files/world/offline-status.json`. Verify no internet is required. Verify Android 16 KB page-size devices if relevant.

**Upgrades:** The installer refuses to overwrite an existing world from a different payload hash; this protects saves but automatic save migration is not implemented. Keep a backup of `files/world/data/saves` and any world customizations before updating; clearing app data/uninstalling deletes the world. Do not treat the debug APK as a release-distribution build.

## Tests actually run

`python3 tests/smoke.py` passed using a mock server and a synthetic cache: asset index references the one extracted cache, ZIP integrity, bootstrap loopback startup, external TCP/fetch rejection, save confirmation and failure on missing cache. `bash -n build.sh`, Node syntax checks and Python syntax checks passed. Every textual patch anchor was verified to occur exactly once in the actual branch source via GitHub. The mock server is not TSPS and the smoke is not an Android runtime test.

**Unresolved:** This environment did not have a usable Android SDK/NDK/Gradle or a reviewed compatible Android Node SDK and could not clone/install/build the full TSPS repository from the build shell. No compiled APK, actual cache archive, Android game login or real save test is included. Runtime memory/worker/SQLite behavior, production dependency packaging, JNI linkage, WebView isolation and all TSPS plugins remain to be validated in CI and on a phone. The 1.5 GB Node old-space cap is an initial unmeasured setting and may need adjusting. Native WebRTC is deliberately excluded; additional platform-specific modules could still require porting. The branch may change, and the patch script deliberately aborts rather than silently modifying unexpected source.

## Source references

- [Upstream README](https://github.com/Bandit-HaxUnit/tsps/blob/fix/phone-hud-stutter/README.md), [server package](https://github.com/Bandit-HaxUnit/tsps/blob/fix/phone-hud-stutter/server/package.json), [cache target](https://github.com/Bandit-HaxUnit/tsps/blob/fix/phone-hud-stutter/server/target.txt), [network implementation](https://github.com/Bandit-HaxUnit/tsps/blob/fix/phone-hud-stutter/server/src/main/typescript/elvarg/net/NetworkBuilder.ts), [client config](https://github.com/Bandit-HaxUnit/tsps/blob/fix/phone-hud-stutter/client/config/clientEnv.ts), [server lifecycle](https://github.com/Bandit-HaxUnit/tsps/blob/fix/phone-hud-stutter/server/src/main/typescript/elvarg/Server.ts).
- [Node.js Mobile Android embedding guide](https://nodejs-mobile.github.io/docs/guide/guide-android/getting-started/).
- TSPS BSD 2-Clause license is copied into both client and server payload at build time. Third-party runtime license materials must also be retained. This kit does not include proprietary game assets or the Node runtime binary.
