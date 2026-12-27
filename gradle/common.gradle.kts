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

val generateCoreSampleModels = tasks.register("generateCoreSampleModels") {
    val outDir = layout.buildDirectory.dir("generated/coreSampleModels")
    outputs.dir(outDir)
    doLast {
        val base = outDir.get().asFile.resolve("assets/rockandstone/models/item")
        val sub = base.resolve("core_sample").apply { mkdirs() }
        fun f(t: String, u: String, i: Int) = """{"uv":[$u],"texture":"#$t","tintindex":$i}"""
        fun box(fr: String, to: String, vararg fs: Pair<String, String>) =
            """{"from":[$fr],"to":[$to],"faces":{${fs.joinToString(",") { (k, v) -> "\"$k\":$v" }}}}"""
        val rims = listOf(
            intArrayOf(6,14,10,15,0,1,1), intArrayOf(5,13,11,14,0,2,1), intArrayOf(4,8,12,13,0,3,1),
            intArrayOf(4,5,12,8,1,8,0),   intArrayOf(4,2,12,5,2,11,-1), intArrayOf(5,1,11,2,2,14,-1), intArrayOf(6,0,10,1,2,15,-1)
        ).map { r ->
            val t = "band${r[4]}"; val lw = "${r[0]},${r[5]},${r[0]+1},${r[5]+1}"; val rw = "${r[2]-1},${r[5]},${r[2]},${r[5]+1}"
            val fs = buildList {
                if (r[6] > 0) add("up" to f(t, lw, r[4])) else if (r[6] < 0) add("down" to f(t, lw, r[4]))
                add("west" to f(t, lw, r[4])); add("east" to f(t, rw, r[4]))
            }
            box("${r[0]},${r[1]},7.5", "${r[2]},${r[3]},8.5", *fs.toTypedArray())
        }
        val baseElems = rims + (0..2).map { b -> box("4,0,7.5", "12,15,8.5", "south" to f("band$b","4,1,12,16",b), "north" to f("band$b","12,1,4,16",b)) }
        val pockets = listOf(intArrayOf(5,5,7,6,6,5), intArrayOf(8,6,10,7,9,6), intArrayOf(8,9,10,10,9,9),
            intArrayOf(6,8,7,9,5,8), intArrayOf(5,11,7,12,6,11), intArrayOf(8,12,10,13,9,12)).mapIndexed { i, p ->
            listOf(
                box("${p[0]},${15-p[3]},7.47", "${p[2]+1},${16-p[1]},8.53", "south" to f("ore_body","${p[0]},${p[1]},${p[2]+1},${p[3]+1}",3+i*2), "north" to f("ore_body","${p[2]+1},${p[1]},${p[0]},${p[3]+1}",3+i*2)),
                box("${p[4]},${15-p[5]},7.47", "${p[4]+1},${16-p[5]},8.53", "south" to f("ore_glint","${p[4]},${p[5]},${p[4]+1},${p[5]+1}",4+i*2), "north" to f("ore_glint","${p[4]+1},${p[5]},${p[4]},${p[5]+1}",4+i*2))
            )
        }
        val pfx = "rockandstone:item/core_sample"
        val tex = (listOf("particle" to "band0", "ore_body" to "ore_body", "ore_glint" to "ore_glint") + (0..2).map { "band$it" to "band$it" }).joinToString(",") { (k, v) -> "\"$k\":\"$pfx/$v\"" }
        val disp = """"ground":{"rotation":[0,0,0],"translation":[0,2,0],"scale":[0.5,0.5,0.5]},"head":{"rotation":[0,180,0],"translation":[0,13,7],"scale":[1,1,1]},"thirdperson_righthand":{"rotation":[0,0,0],"translation":[0,3,1],"scale":[0.55,0.55,0.55]},"firstperson_righthand":{"rotation":[0,-90,25],"translation":[1.13,3.2,1.13],"scale":[0.68,0.68,0.68]},"fixed":{"rotation":[0,180,0],"scale":[1,1,1]}"""
        base.resolve("core_sample_base.json").writeText("""{"gui_light":"front","textures":{$tex},"display":{$disp},"elements":[${baseElems.joinToString(",")}]}""")
        val ov = (1..26).map { c ->
            val bs = intArrayOf(c / 9, (c / 3) % 3, c % 3); val name = "s${bs[0]}${bs[1]}${bs[2]}"
            val elems = baseElems + (0..2).flatMap { b -> (0 until bs[b]).flatMap { k -> pockets[b * 2 + k] } }
            sub.resolve("$name.json").writeText("""{"parent":"rockandstone:item/core_sample_base","elements":[${elems.joinToString(",")}]}""")
            """{"predicate":{"rockandstone:band_mask":${"%.5f".format(java.util.Locale.ROOT, (c - 0.5) / 32.0)}},"model":"rockandstone:item/core_sample/$name"}"""
        }
        base.resolve("core_sample.json").writeText("""{"parent":"rockandstone:item/core_sample_base","overrides":[${ov.joinToString(",")}]}""")
    }
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(generateCoreSampleModels)
    from(generateCoreSampleModels)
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
