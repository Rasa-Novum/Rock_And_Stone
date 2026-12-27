import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.language.jvm.tasks.ProcessResources

apply(from = rootProject.file("gradle/rosetta-repositories.gradle.kts"))

val mc = property("deps.minecraft").toString()
val loader = property("deps.loader").toString()
val targetJavaVersion = property("java_version").toString().toInt()
val modern = mc.startsWith("26.")

group = property("maven_group").toString()
version = "${property("mod.version")}+$mc-$loader"

configure<BasePluginExtension> {
    archivesName.set("rockandstone")
}

repositories {
    mavenCentral()
    maven("https://maven.parchmentmc.org")
}

configure<JavaPluginExtension> {
    toolchain.languageVersion.set(JavaLanguageVersion.of(if (targetJavaVersion == 17) 21 else targetJavaVersion))
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(targetJavaVersion)
    options.encoding = "UTF-8"
}

tasks.withType<JavaExec>().configureEach {
    val toolchains = project.extensions.getByType<JavaToolchainService>()
    javaLauncher.set(toolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    })
}

val rosettaVersion = property("deps.rosetta").toString()
val dataPackFormat = property("data_pack_format").toString()
val resourcePackFormat = property("resource_pack_format").toString()
val fabricLoaderMin = findProperty("deps.fabric_loader_min")?.toString() ?: "*"
val neoforgeVersion = findProperty("deps.neoforge_version")?.toString() ?: ""

tasks.named<ProcessResources>("processResources") {
    val values = mapOf(
        "version" to project.version.toString(),
        "minecraft" to mc,
        "java" to targetJavaVersion.toString(),
        "rosetta" to rosettaVersion,
        "fabric_loader_min" to fabricLoaderMin,
        "neoforge_version" to neoforgeVersion,
        "data_pack_format" to dataPackFormat,
        "resource_pack_format" to resourcePackFormat
    )
    inputs.properties(values)

    filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")) {
        expand(values)
    }

    if (mc != "1.20.1") {
        filesMatching("data/rockandstone/advancements/**/*.json") {
            path = path.replace("/advancements/", "/advancement/")
        }
    }

    val targetPackFormat = if (loader == "fabric") resourcePackFormat else dataPackFormat
    filesMatching("**/pack.mcmeta") {
        filter { line -> line.replace("\"pack_format\": 15", "\"pack_format\": $targetPackFormat") }
    }

    if (loader == "fabric") {
        exclude("META-INF/neoforge.mods.toml")
        exclude("rockandstone.mixins.json")
        exclude("data/rockandstone/worldgen/configured_feature/surface_samples.json")
        exclude("data/rockandstone/worldgen/placed_feature/surface_samples.json")
    } else {
        exclude("fabric.mod.json")
        exclude("**/*.accesswidener")
        exclude("**/mods.toml")
    }
}

val prepareTargetTemplates = tasks.register<Sync>("prepareTargetTemplates") {
    inputs.property("dataPackFormat", dataPackFormat)
    into(layout.buildDirectory.dir("templates"))

    from(rootProject.file("templates/defaultFilters")) {
        into("defaultFilters")
        filesMatching("pack.mcmeta") {
            filter { line -> line.replace("\"pack_format\": 15", "\"pack_format\": $dataPackFormat") }
        }
    }

    from(rootProject.file("templates/testDataPack")) {
        into("testDataPack")
        filesMatching("pack.mcmeta") {
            filter { line -> line.replace("\"pack_format\": 15", "\"pack_format\": $dataPackFormat") }
        }
    }
}

tasks.named("build") {
    dependsOn(prepareTargetTemplates)
}

dependencies {
    val development = if (loader == "fabric" && !modern) "modImplementation" else "implementation"
    val bundling = if (loader == "fabric") "include" else "jarJar"

    for (module in listOf("rosetta", "rosetta-config")) {
        val coordinate = "net.rasanovum.rosetta:$module-${project.name}:$rosettaVersion"
        add(development, coordinate)
        add(bundling, coordinate)
    }
}

tasks.named<Jar>("jar") {
    val projectName = project.name
    inputs.property("projectName", projectName)
    from(rootProject.file("LICENSE.md")) {
        rename { "${it}_$projectName" }
    }
}

// The published mod is self-contained; runtime dependencies are already nested in its jar.
// Keep them on development classpaths, not on the outgoing Maven variants.
configurations.named("runtimeElements") { setExtendsFrom(emptyList()) }

configure<PublishingExtension> {
    publications.create<MavenPublication>("mavenJava") {
        from(components["java"])
    }
}
