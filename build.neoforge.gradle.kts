plugins {
    id("net.neoforged.moddev")
    `maven-publish`
    `java-library`
}

apply(from = rootProject.file("gradle/common.gradle.kts"))

sourceSets.main.get().java.exclude("**/loaders/fabric/**")

neoForge {
    version = property("deps.neoforge_version").toString()
    if (project.name.startsWith("1.")) parchment {
        minecraftVersion = property("deps.minecraft").toString()
        mappingsVersion = property("deps.parchment").toString()
    }
    runs {
        register("client") {
            client()
            ideName = "Rock and Stone ${property("deps.minecraft")} NeoForge Client"
        }
        register("server") {
            server()
            ideName = "Rock and Stone ${property("deps.minecraft")} NeoForge Server"
        }
    }
    mods {
        register("rockandstone") {
            sourceSet(sourceSets.main.get())
        }
    }
}
