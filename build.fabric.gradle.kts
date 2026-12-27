plugins {
    id("fabric-loom")
    `maven-publish`
    `java-library`
}

apply(from = rootProject.file("gradle/common.gradle.kts"))

val mc = property("deps.minecraft").toString()
val modern = mc.startsWith("26.")

// The NeoForge target has its own loader entrypoint and worldgen adapter.
sourceSets.main.get().java.exclude("**/loaders/neoforge/**")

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
}
