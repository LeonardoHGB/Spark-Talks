import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

group = "com.stalks"
version = "0.1.0-SNAPSHOT"

kotlin {
    jvmToolchain(21)
}

dependencies {
    // UI — Compose Multiplatform Desktop
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)

    // XMPP — Smack (mantido da stack antiga)
    implementation(libs.bundles.smack)
    // OMEMO — descomentar quando o E2E entrar em escopo
    // implementation(libs.bundles.smack.omemo)

    // Concorrência + DI + log
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.koin.core)
    runtimeOnly(libs.slf4j.jdk14)

    // Rich-presence: leitura da janela do Spotify (Windows) via JNA
    implementation(libs.jna.platform)

    testImplementation(libs.junit.jupiter)
}

tasks.withType<Test> {
    useJUnitPlatform()
}

compose.desktop {
    application {
        mainClass = "com.stalks.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "STalks"
            packageVersion = "1.0.0"
        }
    }
}
