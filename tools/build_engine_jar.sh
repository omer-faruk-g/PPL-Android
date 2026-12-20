#!/usr/bin/env bash
# HybridEngine evrensel jar'ını (Android arm64 .so gömülü) ana PPL deposundan KAYNAKTAN derler ve APK'nın
# varlıklarına koyar: ZalithLauncher/build/pplAssets/ppl/hybridengine-<sürüm>.jar. Hiçbir ikili dosya git'e girmez.
# Gerekenler: git, Android NDK (ANDROID_NDK_HOME), cmake, make, gcc, JDK 25 (26.4 adaptörü), gradle, curl, python3.
# Ortam: PPL_REPO (varsayılan ana depo), PPL_REF (dal, etiket ya da commit; varsayılan PPL_REF_DEFAULT), PPL_WORK.
# Çıktı: son satırda "PPL_ENGINE_SHA256=<sha>" (CI bunu GITHUB_ENV'e yazar, APK jar'ı bu özetle doğrular).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PPL_REPO="${PPL_REPO:-https://github.com/omer-faruk-g/Photon-Pulse-Launcher.git}"
# Ana depoda HybridEngine 7.6.0 (Uzak Ufuk çıkış çökmesi düzeltmesi dahil) + PPL Bench olan commit. Engine.VERSION ile birlikte güncelle.
PPL_REF_DEFAULT="9407746c846bccd253f7ec1a30f1c1612473bd01"
PPL_REF="${PPL_REF:-$PPL_REF_DEFAULT}"
WORK="${PPL_WORK:-$ROOT/third_party/ppl-main}"
VERSION="$(sed -n 's/.*const val VERSION = "\(.*\)".*/\1/p' "$ROOT/ppl-core/src/main/kotlin/com/photonpulse/core/engine/Engine.kt")"
[[ -n "$VERSION" ]] || { echo "Engine.VERSION okunamadi"; exit 1; }

# Dal, etiket ya da tam commit kimliği: hepsi aynı yoldan (sığ fetch + FETCH_HEAD) alınır.
if [[ ! -d "$WORK/.git" ]]; then
  git init -q "$WORK" && git -C "$WORK" remote add origin "$PPL_REPO"
fi
git -C "$WORK" fetch -q --depth 1 origin "$PPL_REF" && git -C "$WORK" checkout -q --detach FETCH_HEAD
echo "ana depo: $(git -C "$WORK" rev-parse --short HEAD) ($PPL_REF)"

# 1) Android arm64 libengine.so (NDK) -> build/native-android/libengine.so
(cd "$WORK" && bash tools/fetch_third_party.sh && HYBRID_WORK="${RUNNER_TEMP:-/tmp}/ppl-ndk" bash mobile/build_android.sh)

# 2) Derleme için gereken Sodium (yalnız compileOnly, jar'a girmez): Modrinth API'nin verdiği SHA-512 ile doğrulanır.
SODIUM="sodium-fabric-0.7.3+mc1.21.8.jar"
mkdir -p "$WORK/mod/libs"
if [[ ! -f "$WORK/mod/libs/$SODIUM" ]]; then
  META="$(curl -fsSL 'https://api.modrinth.com/v2/project/AANobbMI/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%221.21.8%22%5D')"
  read -r URL SHA512 < <(python3 -c '
import json,sys
want=sys.argv[1]
for v in json.loads(sys.stdin.read()):
    for f in v["files"]:
        if f["filename"]==want:
            print(f["url"], f["hashes"]["sha512"]); sys.exit(0)
sys.exit("sodium dosyasi bulunamadi")' "$SODIUM" <<< "$META")
  curl -fsSL "$URL" -o "$WORK/mod/libs/$SODIUM.part"
  echo "$SHA512  $WORK/mod/libs/$SODIUM.part" | sha512sum -c --quiet
  mv "$WORK/mod/libs/$SODIUM.part" "$WORK/mod/libs/$SODIUM"
fi

# 3) Evrensel jar (Windows motoru ve launcher'lar olmadan; mobil için gerekmez)
(cd "$WORK/mod" && gradle --no-daemon -q universalJar)
JAR="$WORK/mod/build/libs/hybridengine-$VERSION.jar"
[[ -f "$JAR" ]] || { echo "jar yok: $JAR (ana depo surumu $VERSION mi?)"; exit 1; }
unzip -l "$JAR" | grep -q "natives/android-arm64/libengine.so" || { echo "jar'da android-arm64 motoru yok"; exit 1; }

DST="$ROOT/ZalithLauncher/build/pplAssets/ppl"
mkdir -p "$DST"
cp "$JAR" "$DST/"

# 4) PPL Bench (tek dokunuşla FPS testi): ana deponun bench/ klasörü varsa derlenir ve APK'ya pplbench.jar olarak girer.
#    Eski ana depo sürümlerinde bench/ yoktur: o zaman uygulama "FPS testi modülü yok" der.
rm -f "$DST/pplbench.jar"
if [[ -f "$WORK/bench/build.gradle" ]]; then
  (cd "$WORK/bench" && gradle --no-daemon -q build)
  BJAR="$(ls "$WORK"/bench/build/libs/pplbench-*.jar | grep -E 'pplbench-[0-9.]+\.jar$' | head -1)"
  cp "$BJAR" "$DST/pplbench.jar"
  echo "bench: $DST/pplbench.jar ($(( $(stat -c %s "$BJAR") / 1024 )) KB)"
  echo "PPL_BENCH_SHA256=$(sha256sum "$DST/pplbench.jar" | cut -d' ' -f1)"
else
  echo "bench: ana depoda bench/ yok, FPS testi modülü APK'ya girmeyecek"
fi

SHA="$(sha256sum "$DST/hybridengine-$VERSION.jar" | cut -d' ' -f1)"
echo "jar: $DST/hybridengine-$VERSION.jar ($(( $(stat -c %s "$JAR") / 1024 )) KB)"
echo "PPL_ENGINE_SHA256=$SHA"
