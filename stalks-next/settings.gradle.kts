rootProject.name = "stalks-next"

pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
        // Compose Multiplatform dev artifacts
        maven("https://maven.pantheon.jetbrains.space/public/p/compose/dev")
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // Smack RC / snapshots, se necessário
        maven("https://oss.sonatype.org/content/repositories/snapshots")
    }
}
