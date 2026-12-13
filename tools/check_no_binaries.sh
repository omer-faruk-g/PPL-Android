#!/usr/bin/env bash
# Temiz depo kuralı: derlenmiş ikili dosyalar (.apk .aab .so .jar .exe .dll .aar .a .o .class .jks .xz ...) git'te olamaz.
set -euo pipefail
cd "$(dirname "$0")/.."
BAD="$(git ls-files | grep -iE '\.(apk|aab|so|jar|exe|dll|dylib|aar|a|o|class|jks|keystore|xz|zip|7z)$' || true)"
if [[ -n "$BAD" ]]; then
  echo "Depoda yasak ikili dosyalar var:"; echo "$BAD"; exit 1
fi
# ELF / PE / ZIP imzası taşıyan dosya da olmasın (uzantısı değiştirilmiş ikili)
HIT=""
while IFS= read -r -d '' f; do
  case "$(head -c 4 "$f" | od -An -tx1 | tr -d ' \n')" in
    7f454c46|504b0304) HIT+="$f"$'\n' ;;
    4d5a*) HIT+="$f"$'\n' ;;
  esac
done < <(git ls-files -z)
if [[ -n "$HIT" ]]; then echo "Ikili imzali dosyalar:"; printf '%s' "$HIT"; exit 1; fi
echo "temiz: $(git ls-files | wc -l) dosya, ikili yok"
