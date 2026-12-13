# Upstream / Çekirdek altyapı

PPL Android, **Zalith Launcher 2**'nin oyun çalıştırma, JRE, LWJGL, renderer ve dokunmatik kontrol çekirdeğini kullanır.
PPL Android uses the game launching, JRE, LWJGL, renderer and touch-control core of **Zalith Launcher 2**.

| | |
| --- | --- |
| Depo / Repository | https://github.com/ZalithLauncher/ZalithLauncher2 |
| Sabit commit / Pinned commit | `a82ffd63b77cac3803132b953c574f49bc32d793` (2026-12-12) |
| Upstream sürüm / version | 2.9.3 (200053) |
| Lisans / License | GPL-3.0 + README'deki madde 7 ek şartları / Section 7 additional terms |

## İkili dosyalar / Binary files

Upstream deposu yaklaşık 550 MB hazır ikili dosya taşır (`.so`, JRE `.tar.xz`, `.aar`, `.jar`). PPL kuralı gereği bunlar
bu deponun git geçmişine girmez. `tools/fetch_upstream_blobs.sh` derleme öncesinde bunları sabit commit'ten indirir ve
`upstream/blobs.sha256` listesiyle doğrular. Liste dışında ya da hash'i tutmayan dosya derlemeyi durdurur.

The upstream repository ships about 550 MB of prebuilt binaries. They never enter this repository's history:
`tools/fetch_upstream_blobs.sh` downloads them from the pinned commit before a build and verifies each one against
`upstream/blobs.sha256`.

Zalith'in imza anahtarları (`*.jks`), Gradle sarmalayıcı jar'ı ve özel Kullanıcı Sözleşmesi / Gizlilik Politikası
belgeleri alınmaz. / Zalith's signing keys, the Gradle wrapper jar and its proprietary legal documents are not used.

## Yükseltme / Upgrading

1. `UPSTREAM_COMMIT` değerini `tools/fetch_upstream_blobs.sh` içinde değiştir.
2. `tools/upstream_diff.sh <eski> <yeni>` ile metin farkını al, `ZalithLauncher/` altına uygula.
3. `tools/fetch_upstream_blobs.sh --rehash` ile `blobs.sha256` dosyasını yeniden üret, farkı gözden geçir.
4. `./gradlew :ppl-core:test :ZalithLauncher:testDebugUnitTest assembleDebug`.
