# NOTICE

Photon Pulse Launcher (Android) is a modified version of **Zalith Launcher 2**
(https://github.com/ZalithLauncher/ZalithLauncher2, commit `a82ffd63b77cac3803132b953c574f49bc32d793`, 2026-12-12),
Copyright (C) MovTery and contributors, licensed under the GNU General Public License v3.0 with additional terms
(section 7). Zalith Launcher 2 itself builds on PojavLauncher and other projects listed in its About screen.

## Modifications (2026-12-13, Photon Pulse)

- Application id `com.photonpulse.launcher`, name "Photon Pulse Launcher", version 6.2.0 (60200). The internal Kotlin
  package `com.movtery.zalithlauncher` is kept because native JNI symbols depend on it.
- New home screen (categories), 3-step welcome, catalog tab, About card and "Unofficial Modified Version" line on the
  startup screen: `ppl-ui/`, `ppl-core/`, `ZalithLauncher/src/main/java/com/photonpulse/launcher/`.
- Patched upstream files (marked with `PPL:` comments): theme (`ui/theme/*`), launcher/main/about/splash screens,
  navigation keys, `GameLauncher.putJavaArgs` (HybridEngine system properties), settings defaults, Gradle build
  (signing from environment, PPL sources and assets), app icon and splash icon (new vector artwork).
- Zalith update checks and sponsor fetches are disabled; the Terracotta multiplayer tab is replaced by the catalog tab.
- Not included: Zalith's proprietary user agreement / privacy policy, signing keys, prebuilt binaries (fetched and
  verified at build time).
