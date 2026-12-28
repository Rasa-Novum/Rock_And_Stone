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
    maven("https://maven.createmod.net")
    maven("https://maven.ithundxr.dev/mirror")
    maven("https://maven.ithundxr.dev/snapshots")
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

        val res = outDir.get().asFile
        fun writeJson(rel: String, body: String) = res.resolve(rel).apply { parentFile.mkdirs() }.writeText(body)
        fun cf(t: String, u: String, rot: Int = 0) = """{"uv":[$u],"texture":"#$t"${if (rot != 0) ""","rotation":$rot""" else ""}}"""
        fun bx(fr: String, to: String, extra: String = "", vararg fs: Pair<String, String>) =
            """{"from":[$fr],"to":[$to],${if (extra.isNotEmpty()) "$extra," else ""}"faces":{${fs.joinToString(",") { (k, v) -> "\"$k\":$v" }}}}"""
        fun sides4(y0: Int, y1: Int, v0: Int, v1: Int) = arrayOf("north","east","south","west").map { it to cf("4","0,$v0,16,$v1") }.toTypedArray()
        fun tube(y0: Int, y1: Int, u0: Int, u1: Int, v0: Int, v1: Int) = listOf(
            bx("5,$y0,5","11,$y1,5","","north" to cf("bit","$u0,$v0,$u1,$v1"),"south" to cf("bit","$u1,$v0,$u0,$v1")),
            bx("5,$y0,11","11,$y1,11","","north" to cf("bit","$u1,$v0,$u0,$v1"),"south" to cf("bit","$u0,$v0,$u1,$v1")),
            bx("5,$y0,5","5,$y1,11","","east" to cf("bit","$u1,$v0,$u0,$v1"),"west" to cf("bit","$u0,$v0,$u1,$v1")),
            bx("11,$y0,5","11,$y1,11","","east" to cf("bit","$u0,$v0,$u1,$v1"),"west" to cf("bit","$u1,$v0,$u0,$v1"))
        )
        fun ring5(y: Int, face: String, invZ: Boolean) = listOf(
            bx("0,$y,0","16,$y,5","",face to cf("11",if (invZ) "0,11,16,16" else "0,0,16,5")),
            bx("0,$y,11","16,$y,16","",face to cf("11",if (invZ) "0,0,16,5" else "0,11,16,16")),
            bx("0,$y,5","5,$y,11","",face to cf("11","0,5,5,11")),
            bx("11,$y,5","16,$y,11","",face to cf("11","11,5,16,11")),
            bx("5,$y,5","11,$y,11","",face to cf("11","5,4,11,5"))
        )
        val drillPfx = "assets/rockandstone/models/block/mechanical_core_drill"
        val blockElems = listOf(bx("0,10,0","16,16,16","",*sides4(10,16,0,6),"down" to cf("2","0,0,16,16"))) + ring5(16,"up",false) +
            listOf(bx("0,2,0","16,6,16","",*sides4(2,6,10,14),"up" to cf("2","0,0,16,16"))) + ring5(2,"down",true) + listOf(
            bx("0,6,0","0.1,10,16","","east" to cf("4","0,6,16,10"),"west" to cf("4","0,6,16,10")),
            bx("15.9,6,0","16,10,16","","east" to cf("4","0,6,16,10"),"west" to cf("4","0,6,16,10")),
            bx("0,6,15.9","16,10,16","","north" to cf("4","0,6,16,10"),"south" to cf("4","0,6,16,10")),
            bx("0,6,0","16,10,0.1","","north" to cf("4","0,6,16,10"),"south" to cf("4","0,6,16,10"))
        )
        val baseTex = """"2":"block/spruce_log_top","4":"create:block/mixer_base_side","11":"create:block/mechanical_press_top","particle":"create:block/mixer_base_side""""
        writeJson("$drillPfx/block.json","""{"parent":"block/block","ambientocclusion":false,"render_type":"minecraft:cutout","textures":{$baseTex},"elements":[${blockElems.joinToString(",")}]}""")
        writeJson("$drillPfx/collar.json","""{"parent":"block/block","ambientocclusion":false,"textures":{"bore":"rockandstone:block/mechanical_core_drill_bore","particle":"rockandstone:block/mechanical_core_drill_bore"},"elements":[${bx("5.02,16.04,5.02","10.98,16.04,10.98","\"shade\":false","up" to cf("bore","5,5,11,11"))},${bx("5.02,1.96,5.02","10.98,1.96,10.98","\"shade\":false","down" to cf("bore","5,5,11,11"))}]}""")
        writeJson("$drillPfx/head.json","""{"parent":"block/block","ambientocclusion":false,"render_type":"minecraft:cutout","textures":{"bit":"rockandstone:block/mechanical_core_drill_bit","particle":"rockandstone:block/mechanical_core_drill_bit"},"elements":[${(tube(-4,12,0,6,0,16)+tube(12,28,6,12,0,16)).joinToString(",")}]}""")
        fun gearBar(rot: Int) = bx("-1,13.5,6.5","17,16.5,9.5",if (rot != 0) """"rotation":{"angle":$rot,"axis":"y","origin":[8,15,8]}""" else "",
            "north" to cf("cog","7,8,16,9.5"),"east" to cf("cog","5,8,6.5,9.5"),"south" to cf("cog","7,8,16,9.5"),"west" to cf("cog","5,8,6.5,9.5"),"up" to cf("cog","7,6,16,7.5"),"down" to cf("cog","7,6,16,7.5"))
        val itemElems = listOf(
            bx("0,17,0","16,23,16","",*sides4(17,23,0,6),"up" to cf("11","0,0,16,16"),"down" to cf("2","0,0,16,16")),
            bx("0,9,0","16,13,16","",*sides4(9,13,10,14),"up" to cf("2","0,0,16,16"),"down" to cf("11","0,0,16,16")),
            bx("5.02,23.02,5.02","10.98,23.02,10.98","\"shade\":false","up" to cf("bore","5,5,11,11")),
            bx("5.02,8.98,5.02","10.98,8.98,10.98","\"shade\":false","down" to cf("bore","5,5,11,11")),
            gearBar(0), gearBar(45), gearBar(-45),
            bx("6.5,13.5,-1","9.5,16.5,17","","north" to cf("cog","5,8,6.5,9.5"),"east" to cf("cog","7,8,16,9.5"),"south" to cf("cog","5,8,6.5,9.5"),"west" to cf("cog","7,8,16,9.5"),"up" to cf("cog","7,6,16,7.5",90),"down" to cf("cog","7,6,16,7.5",90)),
            bx("2,13.55,2","14,16.45,14","",*arrayOf("north","east","south","west").map { it to cf("cog","0,6,6,7.5") }.toTypedArray(),"up" to cf("cog","4,0,10,6"),"down" to cf("cog","4,0,10,6"))
        ) + tube(1,9,0,6,8,16) + tube(23,31,6,12,0,8)
        val itemDisp = """"thirdperson_righthand":{"rotation":[75,45,0],"translation":[0,2.5,0],"scale":[0.375,0.375,0.375]},"thirdperson_lefthand":{"rotation":[75,45,0],"translation":[0,2.5,0],"scale":[0.375,0.375,0.375]},"firstperson_righthand":{"rotation":[0,45,0],"scale":[0.4,0.4,0.4]},"firstperson_lefthand":{"rotation":[0,225,0],"scale":[0.4,0.4,0.4]},"ground":{"translation":[0,3,0],"scale":[0.25,0.25,0.25]},"gui":{"rotation":[30,225,0],"translation":[0,-2.25,0],"scale":[0.45,0.45,0.45]},"fixed":{"translation":[0,-3,0],"scale":[0.5,0.5,0.5]}"""
        writeJson("assets/rockandstone/models/item/mechanical_core_drill.json","""{"parent":"block/block","ambientocclusion":false,"render_type":"minecraft:cutout","textures":{$baseTex,"cog":"create:block/cogwheel","bit":"rockandstone:block/mechanical_core_drill_bit","bore":"rockandstone:block/mechanical_core_drill_bore"},"elements":[${itemElems.joinToString(",")}],"display":{$itemDisp}}""")
        writeJson("assets/rockandstone/models/block/core_sample_cap.json","""{"textures":{"particle":"minecraft:block/stone"}}""")
        writeJson("assets/rockandstone/blockstates/core_sample_cap.json","""{"variants":{"":{"model":"rockandstone:block/core_sample_cap"}}}""")
        writeJson("assets/rockandstone/blockstates/mechanical_core_drill.json","""{"variants":{"":{"model":"rockandstone:block/mechanical_core_drill/block"}}}""")
        writeJson("data/rockandstone/${if (mc == "1.20.1") "loot_tables" else "loot_table"}/blocks/mechanical_core_drill.json","""{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"rockandstone:mechanical_core_drill"}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]}""")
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
