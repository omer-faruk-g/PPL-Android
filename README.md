# Photon Pulse Launcher (Android)

**Unofficial Modified Version** of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2) ·
Zalith Launcher 2 tabanlı **resmi olmayan değiştirilmiş sürüm**.

Photon Pulse Launcher (PPL) 6.9.0, masaüstü PPL'nin Android istemcisidir. Oyun başlatma, Java çalışma ortamı, LWJGL,
çiziciler (renderer) ve dokunmatik kontroller Zalith Launcher 2'den gelir; arayüz, kimlik ve PPL özellikleri yenidir.

## 🇹🇷 Türkçe

- **Kategoriler:** PvP, Survival, SMP ve kendi kategorilerin. Her kategori kendi izole oyun klasörüdür
  (`versions/PPL-<kimlik>/`). "Hazırla" Minecraft + Fabric + Fabric API + HybridEngine'i tek dokunuşla kurar.
- **Tüm Minecraft sürümleri (6.6.0):** "Tüm sürümler" penceresi Mojang listesindeki her sürümü açar (en eski alfadan
  en yeniye, snapshot ve beta/alfa dahil). HybridEngine yalnız 1.21.4, 1.21.7-1.21.8, 1.21.11 ve 26.4'te çalışır;
  diğer sürümler HybridEngine olmadan açılır (Fabric destekliyorsa Fabric ile, yoksa saf Minecraft).
- **Otomatik güncelleme (6.5.0):** yeni sürüm sitedeki canlı derleme sunucusundan alınır, SHA-256 parmak izi
  GitHub'dan doğrulanır, Android'in onay ekranıyla kurulur (Wi-Fi'de kendiliğinden indirir). Ayrıntı: ana depoda
  `docs/updater.md`.
- **HybridEngine:** APK'ya gömülü `hybridengine-7.1.2.jar` (arm64 motoru içinde) yeni kategorilerde otomatik açılır.
  Oyun, ekranın gerçek tazeleme hızını (`hybridengine.displayHz`, ör. 120 Hz) alır: sunum sınırı artık 60'ta kalmaz.
  Android'de güvenli kısıtlar: kare üretimi ve Hi-Z kapalı; çözünürlük ölçeği yalnız Vulkan ya da Zink'te. Motor
  yüzünden çöken kategori bir sonraki açılışta güvenli moda alınır.
- **Karşılama:** 3 adım: tema (Sıcak Gün Işığı / Sakin Gece), donanım taraması (Adreno/Mali/PowerVR/Xclipse, Vulkan,
  RAM → önerilen çizici ve bellek), ilk kategori.
- **Katalog Pazarı:** [PPL-Catalog](https://github.com/omer-faruk-g/PPL-Catalog) listesi; "Mobil için" (mobile, lowend)
  paketler önde. Kur: manifest SHA-256'sı listeyle, her mod dosyası boyut + SHA-1 + SHA-512 + SHA-256 ile doğrulanır.
- **Forge / NeoForge ve mod arama (6.9.0):** "Hazırla" ekranında Fabric yanında Forge (1.12.2+) ve NeoForge (1.20.1+)
  seçilebilir; Zalith'in kendi kurucusu kullanılır, HybridEngine bu kategorilerde kapalı kalır. Ana ekranda Katalog'un
  yanında "Mod ara" Modrinth / CurseForge arama ekranını seçili kategori için açar.
- **Hesaplar:** Yerel (çevrimdışı) hesap hazır. Microsoft girişi masaüstü PPL ile aynı Azure uygulama kimliğini kullanır:
  CI'da depo değişkeni `PPL_MS_CLIENT_ID` (ya da gizli `OAUTH_CLIENT_ID`) derlemeye girer. Zalith'in kimliği kullanılmaz.

### Derleme

Depo ikili dosya içermez (APK, .so, .jar, .aar, .xz yok). Zalith'in hazır ikili bağımlılıkları derleme sırasında sabit
commit'ten indirilip SHA-256 ile doğrulanır (`tools/fetch_upstream_blobs.sh`, `upstream/blobs.sha256`). HybridEngine
jar'ı ana PPL deposundan kaynaktan derlenir (`tools/build_engine_jar.sh`).

```bash
JAVA21=/yol/jdk-21 JAVA25=/yol/jdk-25 bash tools/build_apk.sh debug   # Linux ya da WSL
```

GitHub Actions (`.github/workflows/android.yml`) temiz depo denetimi, PPL çekirdek testleri, jar + APK derlemesi ve
birim testlerini çalıştırır; APK yüklenmez.

## 🇬🇧 English

PPL 6.9.0 is the Android client of Photon Pulse Launcher (from 6.5.0 it updates itself: the new APK comes from the
website's live build server, its SHA-256 is checked against GitHub and Android's own install screen confirms it): categories with isolated game folders, one-tap
Fabric + HybridEngine setup, a 3-step welcome with GPU/Vulkan detection, and the PPL Catalog market (mobile packs first,
every file checked against SHA-512 and SHA-256). 6.9.0 adds Forge / NeoForge categories (Zalith's own installer,
HybridEngine stays off there), a "Find mods" button next to the Catalog (Modrinth / CurseForge search for the selected
category) and Microsoft sign-in with the same Azure app ID as desktop PPL (repository variable `PPL_MS_CLIENT_ID`). Game launching, the Java runtime, LWJGL, renderers and touch controls
come from Zalith Launcher 2. No binaries are stored in this repository; see "Derleme" above.

## Lisans ve atıf / License and attribution

GPL-3.0 ([LICENSE](LICENSE)). Zalith Launcher 2 © MovTery and contributors, GPL-3.0 with additional terms under
section 7 (see [upstream/README.zl2.en.md](upstream/README.zl2.en.md)): this build is clearly marked as an unofficial
modified version, does not use the name "ZalithLauncher"/"ZL", keeps the copyright notices shown by the program, and does
not bundle Zalith's proprietary user agreement or privacy policy. Changes are listed in [NOTICE.md](NOTICE.md).
