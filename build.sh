#!/usr/bin/env bash
# Build the all-in-one offline APK on a networked Linux build host.
set -euo pipefail
KIT=$(cd -- "$(dirname -- "$0")" && pwd)
: "${TSPS_NODE_SDK_ZIP:?Set path to reviewed full Android Node 22.16+ mobile SDK ZIP}"
: "${TSPS_NODE_SDK_SHA256:?Set the independently verified SDK ZIP SHA-256}"
[[ $TSPS_NODE_SDK_SHA256 =~ ^[a-fA-F0-9]{64}$ ]] || { echo 'Invalid SHA256'; exit 1; }
SDK=$(realpath "$TSPS_NODE_SDK_ZIP")
printf '%s  %s\n' "$TSPS_NODE_SDK_SHA256" "$SDK" | sha256sum -c -
OUTPUT="$KIT/output"
mkdir -p "$OUTPUT" "$KIT/work"
STAGE=$(mktemp -d "$KIT/work/build.XXXXXX")
trap 'rm -rf "$STAGE"' EXIT
if [[ -n ${TSPS_REPO_DIR:-} ]]; then
  git clone --no-local --single-branch --branch fix/phone-hud-stutter "$TSPS_REPO_DIR" "$STAGE/tsps"
else
  git clone --single-branch --branch fix/phone-hud-stutter https://github.com/Bandit-HaxUnit/tsps.git "$STAGE/tsps"
fi
cd "$STAGE/tsps"
yarn_cmd(){ npm exec --yes --package @yarnpkg/cli-dist@4.12.0 -- yarn "$@"; }
node "$KIT/patch-upstream.mjs" "$PWD"
# Host build only: skip native addon install (offline server never imports node-datachannel).
export YARN_ENABLE_SCRIPTS=false
npm run setup
yarn_cmd --cwd server ensure-cache
yarn_cmd --cwd server build
TARGET=$(tr -d '\r\n' < server/target.txt)
[[ "$TARGET" =~ ^osrs-[0-9]+_[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]
# Keep upstream client lint warnings visible without failing APK packaging.
CI=false PUBLIC_URL=/ REACT_APP_TSPS_OFFLINE=1 REACT_APP_CACHE_BASE_URL=/caches/ \
 REACT_APP_DEFAULT_WS_URL=ws://127.0.0.1:43594 REACT_APP_DEFAULT_SERVER_ADDRESS=127.0.0.1:43594 \
 REACT_APP_DEFAULT_SERVER_SECURE=false REACT_APP_DEFAULT_SERVER_NAME='Offline World' \
 REACT_APP_SERVERS_JSON='[{"name":"Offline World","address":"127.0.0.1:43594","secure":false,"maxPlayers":1}]' \
 yarn_cmd --cwd client build
# Build an isolated runtime dependency tree from the locked server manifest.
yarn_cmd --cwd server workspaces focus --production
ASSETS="$KIT/android/app/src/main/assets"
rm -rf "$ASSETS"; mkdir -p "$ASSETS/web" "$STAGE/world"
cp -a client/build/. "$ASSETS/web/"
rm -rf "$ASSETS/web/caches" # cache is served directly from extracted world; no duplicate APK copy
cp LICENSE "$ASSETS/web/TSPS-LICENSE.txt"
# Include tracked server data/plugins and the actual built output, not host secrets or saves.
git archive HEAD server/data server/plugins server/target.txt | tar -x -C "$STAGE"
mv "$STAGE/server/"* "$STAGE/world/"
rm -rf "$STAGE/world/data/saves" "$STAGE/world/data/logs"
mkdir -p "$STAGE/world/data/saves" "$STAGE/world/caches"
cp -a server/dist "$STAGE/world/"
cp -a "server/caches/$TARGET" "$STAGE/world/caches/"
cp server/caches/caches.json "$STAGE/world/caches/"
cp "$KIT/runtime/offline-entry.cjs" "$STAGE/world/"
cp LICENSE "$STAGE/world/TSPS-LICENSE.txt"
cp server/package.json "$STAGE/world/"
cp -aL server/node_modules "$STAGE/world/"
rm -rf "$STAGE/world/node_modules/.bin" "$STAGE/world/node_modules/node-datachannel" "$STAGE/world/node_modules/.cache"
# Do not ship host-native binaries; fail if a required module needs one on Android.
find "$STAGE/world/node_modules" -name '*.node' -type f -delete
python3 "$KIT/runtime/pack-world.py" "$STAGE/world" "$ASSETS/world.zip"
sha256sum "$ASSETS/world.zip" | cut -d ' ' -f1 > "$ASSETS/world-version.txt"
# Extract only the reviewed arm64 shared library. Include SDK license notices where provided.
python3 "$KIT/runtime/install-sdk.py" "$SDK" "$KIT/android/app/libnode" "$ASSETS/web"
node "$KIT/index-assets.mjs" "$ASSETS" "$STAGE/world/caches"
printf '%s\n' "commit=$(git rev-parse HEAD)" "cache=$TARGET" "node_sdk_sha256=$TSPS_NODE_SDK_SHA256" "mode=offline-arm64" > "$OUTPUT/build-info.txt"
cd "$KIT/android"
gradle --no-daemon :app:assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk "$OUTPUT/tsps-offline.apk"
ls -lh "$OUTPUT"
