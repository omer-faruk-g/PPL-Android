# Photon Pulse Launcher (Android)

**Unofficial Modified Version** of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2) ·
Zalith Launcher 2 tabanlı **resmi olmayan değiştirilmiş sürüm**.

Photon Pulse Launcher (PPL) 7.0.0, masaüstü PPL'nin Android istemcisidir. Oyun başlatma, Java çalışma ortamı, LWJGL,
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
- **Skin editörü (7.0.0):** Telefonda skin çiz: 3B önizleme (döndür ya da doğrudan modelin üstüne boya), parça parça
  büyük pikselli doku (baş, gövde, kollar, bacaklar; iç ve dış katman), kalem, silgi, kova, damlalık, koyulaştır/aydınlat,
  sağ-sol ayna, geri al/yinele, klasik/ince model, özgün PPL şablonları, PNG aç/kaydet (eski 64x32 skin'ler 64x64'e
  çevrilir). "Uygula" yerel hesapta skin'i hesaba yazar (oyunda sen görürsün; sunucuda SkinsRestorer varsa /skin ile
  paylaşılır), Microsoft hesabında Mojang'a resmi yükleme yapar (herkes görür).
- **Hesap ekranı (7.0.0):** Masaüstü PPL'deki 5 hesap türü: Şifresiz, Şifreli, Mail (e-posta + şifre), Microsoft ve
  PhotonChat (5 haneli kod, uygulamada onay + doğrulama kodu, sonra hesap oluşturma). Şifre ve e-posta yalnız telefonda
  durur (PBKDF2-HMAC-SHA256, 100 000 tur); Şifreli/Mail hesabın şifresi Oyna'da bir kez sorulur. Zalith'in hesap ekranı
  "Gelişmiş" altında kalır (başka giriş sunucuları, pelerin).
- **Spotify Connect (7.3.0):** Müzik > YouTube ve Spotify altında, isteğe bağlı: telefondaki, bilgisayardaki ya da
  hoparlördeki Spotify'ı tam yönet (cihaz seçimi, ses, karıştır, tekrar, şarkıda ileri geri). Spotify'ın kuralı gereği
  (Şubat 2026: yalnız Premium, uygulama başına 5 kullanıcı) herkes kendi ücretsiz Spotify uygulamasının Client ID'sini girer;
  gizli anahtar yok (PKCE), geri dönüş `http://127.0.0.1:43819/callback` (masaüstüyle aynı adres), belirteçler Android
  Keystore ile şifreli.
- **Müzik Merkezi (7.2.0):** Masaüstü PPL'deki müzik çalar telefonda: hazır reklamsız radyolar (Lo-Fi, Synthwave, Gaming
  Beats, Odak), telefondaki bir müzik klasörü (yalnız seçtiğin klasör okunur; MP3, FLAC, WAV, OGG, M4A; karışık çal) ve
  Spotify / YouTube için açma + medya tuşları. Müzik kendi `:music` sürecinde çalar: oyun açıkken launcher uykuya geçse de
  sürer, bildirimden ve kilit ekranından yönetilir. HybridEngine'li kategorilerde oyunun içinde "Şu an çalıyor" kutusu ve
  oyun müziğini kısma (masaüstüyle aynı 127.0.0.1 köprüsü). Ana ekranın üst satırında mini çalar.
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

PPL 7.0.0 is the Android client of Photon Pulse Launcher (from 6.5.0 it updates itself: the new APK comes from the
website's live build server, its SHA-256 is checked against GitHub and Android's own install screen confirms it): categories with isolated game folders, one-tap
Fabric + HybridEngine setup, a 3-step welcome with GPU/Vulkan detection, and the PPL Catalog market (mobile packs first,
every file checked against SHA-512 and SHA-256). 6.9.0 adds Forge / NeoForge categories (Zalith's own installer,
HybridEngine stays off there), a "Find mods" button next to the Catalog (Modrinth / CurseForge search for the selected
category) and Microsoft sign-in with the same Azure app ID as desktop PPL (repository variable `PPL_MS_CLIENT_ID`). Game launching, the Java runtime, LWJGL, renderers and touch controls
come from Zalith Launcher 2. 7.0.0 adds a skin editor (3D preview you can rotate or paint on, per-part pixel grid with
inner/outer layers, pencil/eraser/fill/eyedropper/darken/lighten, left-right mirror, undo/redo, classic/slim, original PPL
templates, PNG open/save; "Apply" writes the skin to a local account or uploads it to Mojang for a Microsoft account) and
the desktop account screen with the same five account types: no password, password, mail, Microsoft and PhotonChat
(passwords stay on the phone as PBKDF2 hashes and are asked once when you press Play). 7.2.0 brings the desktop Music
Center to the phone: built-in ad-free radio stations, a music folder you pick (MP3/FLAC/WAV/OGG/M4A, shuffle), open + media
keys for Spotify and YouTube, playback in its own process (keeps playing while the launcher sleeps during the game,
controls in the notification) and the in-game "Now playing" box with game-music ducking in HybridEngine categories. 7.3.0
adds optional Spotify Connect (Premium, your own free Spotify app Client ID, PKCE sign-in, tokens encrypted with Android
Keystore): device switching, volume, shuffle, repeat and seek for Spotify on the phone, PC or a speaker. No binaries are stored in this repository; see "Derleme" above.

## Lisans ve atıf / License and attribution

GPL-3.0 ([LICENSE](LICENSE)). Zalith Launcher 2 © MovTery and contributors, GPL-3.0 with additional terms under
section 7 (see [upstream/README.zl2.en.md](upstream/README.zl2.en.md)): this build is clearly marked as an unofficial
modified version, does not use the name "ZalithLauncher"/"ZL", keeps the copyright notices shown by the program, and does
not bundle Zalith's proprietary user agreement or privacy policy. Changes are listed in [NOTICE.md](NOTICE.md).
