#!/usr/bin/env bash
# Telefona kurulacak PPL APK'sını kendi bilgisayarında derler (Linux ya da Windows'ta WSL). Çıktı git'e girmez.
# Gerekenler: JDK 21 ve JDK 25, Android SDK (ANDROID_HOME) + NDK (ANDROID_NDK_HOME), Rust + cargo-ndk (PetLib),
# cmake, make, gcc, gradle 9.x, curl, python3.
# Kullanım: JAVA21=/yol/jdk-21 JAVA25=/yol/jdk-25 bash tools/build_apk.sh [debug|release]
#   release için: PPL_KEYSTORE, PPL_STORE_PASSWORD, PPL_KEY_ALIAS, PPL_KEY_PASSWORD (kendi anahtarın).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VARIANT="${1:-debug}"
: "${JAVA21:?JDK 21 klasoru (JAVA21=...)}"
: "${JAVA25:?JDK 25 klasoru (JAVA25=...)}"
cd "$ROOT"
bash tools/check_no_binaries.sh
bash tools/fetch_upstream_blobs.sh
SHA_LINE="$(JAVA_HOME="$JAVA25" PATH="$JAVA25/bin:$PATH" bash tools/build_engine_jar.sh | tee /dev/stderr | grep '^PPL_ENGINE_SHA256=' | tail -1)"
export "${SHA_LINE?}"
[[ "$VARIANT" == debug ]] && bash tools/make_debug_keystore.sh
TASK=":ZalithLauncher:assemble${VARIANT^}"
JAVA_HOME="$JAVA21" PATH="$JAVA21/bin:$PATH" gradle --no-daemon -p "$ROOT" "$TASK" -Darch=arm64
ls -la ZalithLauncher/build/outputs/apk/"$VARIANT"/*.apk
echo "APK hazir. GitHub'a yukleme: proje kurali geregi ikili dosyalar yayinlanmaz."
