#!/usr/bin/env bash
# Zalith Launcher 2 ikili dosyalarını (git geçmişimizde olmayan .so/.xz/.aar/.jar) sabit commit'ten indirir ve
# upstream/blobs.sha256 ile doğrular. Kullanım: tools/fetch_upstream_blobs.sh [--rehash]
#   --rehash: indirilen dosyalardan blobs.sha256 dosyasını yeniden yazar (upstream yükseltmesi için).
set -euo pipefail
UPSTREAM_REPO="https://github.com/ZalithLauncher/ZalithLauncher2.git"
UPSTREAM_COMMIT="a82ffd63b77cac3803132b953c574f49bc32d793"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LIST="$ROOT/upstream/blobs.sha256"
CACHE="${PPL_UPSTREAM_CACHE:-$ROOT/third_party/zl2}"
REHASH=0; [[ "${1:-}" == "--rehash" ]] && REHASH=1

if [[ ! -d "$CACHE/.git" ]]; then
  mkdir -p "$CACHE"
  git -C "$CACHE" init -q
  git -C "$CACHE" remote add origin "$UPSTREAM_REPO"
fi
if [[ "$(git -C "$CACHE" rev-parse -q --verify HEAD 2>/dev/null || true)" != "$UPSTREAM_COMMIT" ]]; then
  echo "upstream: $UPSTREAM_COMMIT indiriliyor"
  git -C "$CACHE" fetch -q --depth 1 origin "$UPSTREAM_COMMIT"
  git -C "$CACHE" checkout -q --detach FETCH_HEAD
fi
[[ "$(git -C "$CACHE" rev-parse HEAD)" == "$UPSTREAM_COMMIT" ]] || { echo "upstream commit tutmuyor"; exit 1; }

if [[ $REHASH == 1 ]]; then
  (cd "$CACHE" && git ls-files | grep -E '\.(so|xz|aar|jar|glb|gltf|blend|z|zip|7z|bin)$' \
     | grep -v '^gradle/wrapper/' | xargs sha256sum) > "$LIST"
  echo "blobs.sha256 yeniden yazildi: $(wc -l < "$LIST") dosya"
fi

n=0
while read -r sum path; do
  [[ -z "$sum" || "$sum" == \#* ]] && continue
  src="$CACHE/$path"; dst="$ROOT/$path"
  [[ -f "$src" ]] || { echo "eksik upstream dosyasi: $path"; exit 1; }
  got="$(sha256sum "$src" | cut -d' ' -f1)"
  [[ "$got" == "$sum" ]] || { echo "SHA-256 tutmuyor: $path"; exit 1; }
  mkdir -p "$(dirname "$dst")"
  cp -f "$src" "$dst"
  n=$((n + 1))
done < "$LIST"
echo "upstream ikilileri hazir: $n dosya dogrulandi ($UPSTREAM_COMMIT)"
