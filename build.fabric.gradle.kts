plugins {
    id("fabric-loom")
    `maven-publish`
    `java-library`
}

apply(from = rootProject.file("gradle/common.gradle.kts"))

val mc = property("deps.minecraft").toString()
val modern = mc.startsWith("26.")

sourceSets.main.get().java.exclude("**/loaders/neoforge/**", "**/compat/sable/**")
if (mc != "1.20.1") sourceSets.main.get().java.exclude("**/compat/create/**")

repositories {
    if (mc == "1.20.1") {
        maven("https://mvn.devos.one/snapshots") { content { includeGroup("com.simibubi.create"); includeGroup("com.tterrag.registrate_fabric"); includeGroup("io.github.tropheusj") } }
        maven("https://mvn.devos.one/releases") { content { includeGroup("io.github.fabricators_of_create.Porting-Lib") } }
        maven("https://raw.githubusercontent.com/Fuzss/modresources/main/maven") { content { includeGroup("fuzs.forgeconfigapiport") } }
        maven("https://maven.jamieswhiteshirt.com/libs-release") { content { includeGroup("com.jamieswhiteshirt") } }
    }
}

loom {
    mods {
        register("rockandstone") {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    val dependency = if (modern) "implementation" else "modImplementation"
    minecraft("com.mojang:minecraft:$mc")
    if (!modern) "mappings"(loom.officialMojangMappings())
    add(dependency, "net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    add(dependency, "net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    if (mc == "1.20.1") {
        modImplementation("com.simibubi.create:create-fabric:6.0.8.1+build.1744-mc1.20.1") {
            exclude(group = "dev.engine-room.flywheel", module = "flywheel-fabric-api-$mc")
        }
    }
}
