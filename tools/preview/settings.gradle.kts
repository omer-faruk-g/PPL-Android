// Masaüstü önizleme: ppl-ui ekranlarını Android cihaz/emülatör olmadan Compose Desktop ile çizer ve PNG yazar.
// Kullanım: gradle -p tools/preview run --args="<çıktı klasörü>"
pluginManagement { repositories { gradlePluginPortal(); mavenCentral(); maven("https://maven.google.com") } }
dependencyResolutionManagement { repositories { mavenCentral(); maven("https://maven.google.com") } }
rootProject.name = "ppl-preview"
