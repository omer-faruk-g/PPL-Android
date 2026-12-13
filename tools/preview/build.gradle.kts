plugins {
    kotlin("jvm") version "1.9.22"
    id("org.jetbrains.compose") version "1.5.12"
    application
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

sourceSets.main {
    kotlin.srcDir("../../ppl-ui/src/main/kotlin")
    kotlin.srcDir("../../ppl-core/src/main/kotlin")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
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
