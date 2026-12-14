plugins {
    kotlin("jvm") version "2.4.21"
    `java-library`
}

group = "com.photonpulse"
version = "6.2.0"

// Uygulama Java 17 hedefler; derleyen JDK 17+ olabilir (CI 17, yerel 21)
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("com.google.code.gson:gson:2.15.0")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // i18n testi uygulamanın strings.xml dosyalarını, kaynak testi ppl-ui kaynaklarını okur
    systemProperty("ppl.repoRoot", rootDir.parentFile.absolutePath)
    // Masaüstü JVM'i "Origin" başlığını engeller; Android'in HttpURLConnection'ı (OkHttp) engellemez. Güncelleyici
    // testi köprüye giden Origin başlığını doğrular.
    systemProperty("sun.net.http.allowRestrictedHeaders", "true")
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
