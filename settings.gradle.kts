pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.kikugie.dev/releases")
        maven("https://maven.fabricmc.net/")
        maven("https://maven.neoforged.net/releases/")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.kikugie.stonecutter") version "0.9.7"
}

rootProject.name = "rockandstone"

stonecutter {
    create(rootProject) {
        fun match(mc: String, vararg loaders: String) = loaders.forEach { loader ->
            version("$mc-$loader", mc).buildscript("build.$loader.gradle.kts")
        }
        match("1.20.1", "fabric")
        match("1.21.1", "fabric", "neoforge")
        vcsVersion = "1.20.1-fabric"
    }
}
