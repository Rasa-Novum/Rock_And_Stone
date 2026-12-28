plugins {
    id("net.neoforged.moddev")
    `maven-publish`
    `java-library`
}

apply(from = rootProject.file("gradle/common.gradle.kts"))

sourceSets.main.get().java.exclude("**/loaders/fabric/**")

repositories {
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
    exclusiveContent {
        forRepository { maven("https://maven.ryanhcode.dev/releases") }
        filter { includeGroup("dev.ryanhcode.sable-companion") }
    }
}

dependencies {
    implementation("maven.modrinth:create:UjX6dr61")
    implementation("net.createmod.ponder:ponder-neoforge:1.0.82+mc1.21.1")
    compileOnly("dev.engine-room.flywheel:flywheel-neoforge-api-1.21.1:1.0.6")
    runtimeOnly("dev.engine-room.flywheel:flywheel-neoforge-1.21.1:1.0.6")
    implementation("com.tterrag.registrate:Registrate:MC1.21-1.3.0+67")
    compileOnly("dev.ryanhcode.sable-companion:sable-companion-common-1.21.1:1.6.0")
}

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
