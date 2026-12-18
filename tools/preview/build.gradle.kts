plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    application
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

sourceSets.main {
    kotlin.srcDir("../../ppl-ui/src/main/kotlin")
    kotlin.srcDir("../../ppl-core/src/main/kotlin")
}

dependencies {
    // Compose 1.5.x çalışma zamanı androidx.collection istemez (bulutta dl.google.com kapalı); derleyici eklentisi
    // Kotlin 2.x ile gelir (ppl-core Kotlin 2.4 sözdizimi kullanır).
    implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:1.5.12")
    implementation("org.jetbrains.compose.material3:material3-desktop:1.5.12")
    implementation("com.google.code.gson:gson:2.15.0")
}

application { mainClass.set("com.photonpulse.preview.MainKt") }
tasks.named<JavaExec>("run") {
    workingDir = rootDir
    systemProperty("ppl.repoRoot", rootDir.parentFile.parentFile.absolutePath)
}

// Bulut korumalı alanında dl.google.com kapalı: androidx JVM eserleri olmadan çalışır (önizleme yaşam döngüsü kullanmaz)
configurations.all {
    exclude(group = "androidx.lifecycle")
    exclude(group = "androidx.savedstate")
    exclude(group = "androidx.annotation")
    exclude(group = "androidx.collection")
}
