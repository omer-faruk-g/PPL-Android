// PPL çekirdeği: Android'den bağımsız (saf Kotlin/JVM) mantık. Uygulama bu kaynakları doğrudan derler
// (ZalithLauncher/build.gradle.kts, variant.sources.kotlin); testler tek başına koşar: `gradle -p ppl-core test`.
rootProject.name = "ppl-core"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}
