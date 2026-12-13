#!/usr/bin/env bash
# Hata ayıklama imza anahtarı (ZalithLauncher/ppl_debug.jks) yoksa üretir. Anahtar depoya girmez (.gitignore: *.jks).
# Sürüm imzası için kendi anahtarını PPL_KEYSTORE / PPL_STORE_PASSWORD / PPL_KEY_ALIAS / PPL_KEY_PASSWORD ile ver.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
KS="$ROOT/ZalithLauncher/ppl_debug.jks"
[[ -f "$KS" ]] && { echo "var: $KS"; exit 0; }
keytool -genkeypair -v -keystore "$KS" -storepass android -keypass android -alias ppl_debug \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=PPL Debug, O=Photon Pulse, C=TR" >/dev/null
echo "uretildi: $KS"
