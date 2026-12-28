import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.LinkOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.HexFormat

plugins {
    id("net.minecraftforge.gradle") version "6.0.54"
    java
}
group = "com.goodcontent"
version = "0.1.0"
base { archivesName.set("underwater-city-dimension") }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
// Include the pure core in the development mod source set as well as the distributable jar.
// Forge's secure mod class loader does not treat an arbitrary project jar as mod code.
sourceSets.main { java.srcDir("planner/src/main/java") }
repositories { mavenCentral(); maven("https://maven.minecraftforge.net"); maven("https://www.cursemaven.com") }
val profile = providers.gradleProperty("profile").getOrElse("core")
require(profile in listOf("core", "structural", "visual")) { "Unknown dependency profile" }
val paletteProfile = providers.gradleProperty("paletteProfile").getOrElse("vanilla_core")
require(paletteProfile in listOf("vanilla_core", "authored_modded")) { "Unknown paletteProfile; explicitly select vanilla_core or authored_modded" }
require(paletteProfile != "authored_modded" || profile != "core") { "authored_modded requires structural or visual dependency profile; no automatic downgrade" }
val fixtureSeed=providers.gradleProperty("fixtureSeed").getOrElse("7182").also { it.toLong() }
val restartPhase=providers.gradleProperty("restartPhase").getOrElse("none")
require(restartPhase in listOf("none","write","read")) { "Unknown restart phase" }
val emptyFixture=providers.gradleProperty("emptyFixture").getOrElse("false").toBooleanStrict()
require(!emptyFixture||restartPhase=="none") { "Empty traversal fixture cannot consume a restart world" }
val clientReview=providers.gradleProperty("clientReview").getOrElse("false").toBooleanStrict()
val clientTraversal=providers.gradleProperty("clientTraversal").getOrElse("false").toBooleanStrict()
require(!(clientTraversal&&clientReview)) { "Normal movement cannot share spectator camera fixtures" }
require(!clientReview && !clientTraversal && !emptyFixture && restartPhase=="none") {
    "Legacy v11 world scenarios are retired. Use metropolisReview, metropolisJourney, and metropolisScenario=bootstrap/collision/structure/restart-write/restart-read in fresh roots."
}
val metropolisScenario=providers.gradleProperty("metropolisScenario").getOrElse("none")
require(metropolisScenario in listOf("none","bootstrap","collision","structure","restart-write","restart-read")) { "Unknown metropolisScenario" }
require(metropolisScenario=="none" || profile!="core") { "Metropolis native checks require structural or visual provider profile" }
val metropolisReview=providers.gradleProperty("metropolisReview").getOrElse("false").toBooleanStrict()
require(!metropolisReview || (!clientReview&&!clientTraversal&&metropolisScenario=="none")) { "Metropolis capture is a separate client scenario" }
val metropolisJourney=providers.gradleProperty("metropolisJourney").getOrElse("none")
require(metropolisJourney in listOf("none","walk","rail")) { "Unknown metropolisJourney; explicitly select walk or rail" }
require(metropolisJourney=="none" || (profile!="core"&&!metropolisReview&&!clientReview&&!clientTraversal&&metropolisScenario=="none")) { "Ordinary journey needs its own structural/visual client fixture" }
// Use the same fail-closed containment/ownership validation for direct Gradle
// invocations as for scripts/gradle_isolated.sh. No shared review/player paths.
val workRoot = file(providers.exec {
    commandLine("python3", "-B", "scripts/work_paths.py")
}.standardOutput.asText.get().trim())
val tmpRoot = workRoot.resolve("tmp").also { it.mkdirs() }
minecraft {
    mappings("official", "1.20.1")
    accessTransformer(file("src/main/resources/META-INF/accesstransformer.cfg"))
    copyIdeResources = true
    runs {
        configureEach {
            workingDirectory(workRoot.resolve("$name/$profile"))
            jvmArgs("-Xmx6G", "-XX:ActiveProcessorCount=2", "-Djava.io.tmpdir=${tmpRoot.absolutePath}")
            property("forge.logging.console.level", "info")
            property("terminal.jline", "false")
            property("terminal.ansi", "false")
            property("mixin.env.remapRefMap", "true")
            property("mixin.env.refMapRemappingFile", file("build/createSrgToMcp/output.srg").absolutePath)
            property("abyssal.harness", "true")
            property("abyssal.paletteProfile", paletteProfile)
            property("abyssal.expectedSeed", fixtureSeed)
            property("abyssal.metropolisScenario", metropolisScenario)
            mods { create("underwater_city") { source(sourceSets.main.get()) } }
        }
        create("client") {
            if(metropolisJourney!="none") {
                // Omit the property completely for inactive runs: the client fails
                // closed on any nonempty value other than walk|rail.
                property("abyssal.metropolisJourney", metropolisJourney)
                property("abyssal.metropolisJourney.output", workRoot.resolve("metropolis-journey").absolutePath)
                property("jna.library.path", workRoot.resolve("native-deps/flite-runtime/lib").absolutePath)
                args("--quickPlaySingleplayer", "metropolis-review-world", "--width", "1280", "--height", "720")
            }
            if(metropolisReview) {
                property("abyssal.metropolisReview", "true")
                property("abyssal.metropolisReview.output", workRoot.resolve("metropolis-captures").absolutePath)
                property("jna.library.path", workRoot.resolve("native-deps/flite-runtime/lib").absolutePath)
                args("--quickPlaySingleplayer", "metropolis-review-world", "--width", "1280", "--height", "720")
            }
            if(clientTraversal) {
                property("abyssal.traversal", "true")
                property("jna.library.path", workRoot.resolve("native-deps/flite-runtime/lib").absolutePath)
                property("abyssal.traversal.output", workRoot.resolve("traversal-captures").absolutePath)
                args("--quickPlaySingleplayer", "traversal-world", "--width", "1280", "--height", "720")
            }
            if(clientReview) {
                property("abyssal.review", "true")
                property("jna.library.path", workRoot.resolve("native-deps/flite-runtime/lib").absolutePath)
                property("abyssal.review.output", workRoot.resolve("client-captures").absolutePath)
                args("--quickPlaySingleplayer", "review-world", "--width", "1280", "--height", "720")
            }
        }
        create("server") {
            arg("--nogui")
            // Alpha13's optional client view-distance mixins are in its common
            // list. Use its supported narrow override on dedicated runs only;
            // C2ME worldgen/lighting/physics compatibility stays enabled.
            jvmArgs("-Dc2me.base.config.override.clientSideConfig.modifyMaxVDConfig.enabled=false")
        }
        create("gameTestServer") {
            workingDirectory(workRoot.resolve("gametest/$profile"))
            jvmArgs("-Dc2me.base.config.override.clientSideConfig.modifyMaxVDConfig.enabled=false")
            property("abyssal.restartPhase", restartPhase)
            property("abyssal.expectedSeed", fixtureSeed)
            property("abyssal.emptyFixture", emptyFixture.toString())
            property("forge.enableGameTest", "true")
            property("forge.gameTestServer", "true")
            property("forge.enabledGameTestNamespaces", "underwater_city,minecraft")
            arg("--nogui")
        }
    }
}
dependencies {
    minecraft("net.minecraftforge:forge:1.20.1-47.4.13")
    compileOnly(fg.deobf("curse.maven:realistic-block-physics-375616:6393411"))
    compileOnly(fg.deobf("curse.maven:realistic-physics-1030082:6026115"))
    if(profile != "core") {
        runtimeOnly(fg.deobf("curse.maven:realistic-block-physics-375616:6393411"))
        runtimeOnly(fg.deobf("curse.maven:realistic-physics-1030082:6026115"))
        runtimeOnly(fg.deobf("curse.maven:c2me-1484205:7746800"))
    }
    if(paletteProfile == "authored_modded") {
        runtimeOnly(fg.deobf("curse.maven:createdeco-509285:6373226"))
        runtimeOnly(fg.deobf("curse.maven:immersive-weathering-592449:6116941"))
        runtimeOnly(fg.deobf("curse.maven:create-328085:7178761"))
        runtimeOnly(fg.deobf("curse.maven:moonlight-499980:9493250"))
    }
    if(profile == "visual") {
        runtimeOnly(fg.deobf("curse.maven:embeddium-908741:5681725"))
        runtimeOnly(fg.deobf("curse.maven:oculus-581495:6020952"))
        runtimeOnly(fg.deobf("curse.maven:distant-horizons-508933:7375280"))
    }
}
tasks.withType<JavaExec>().configureEach {
    if(name in listOf("runClient","runServer","runGameTestServer")) {
        // Providers append after the inherited JVM arguments without mutating
        // ForgeGradle's finalized task inputs or copied RunConfig objects.
        jvmArgumentProviders.add(org.gradle.process.CommandLineArgumentProvider {
            listOf("-Djava.net.preferIPv6Addresses=false")
        })
    }
}
tasks.withType<JavaCompile>().configureEach { options.release.set(17) }
val runtimeJar = tasks.named<Jar>("jar") {
    finalizedBy("reobfJar")
}.flatMap { it.archiveFile }
tasks.matching { it.name == "reobfJar" }.configureEach {
    doLast {
        val digest = MessageDigest.getInstance("SHA-256")
        runtimeJar.get().asFile.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val size = input.read(buffer)
                if (size == -1) break
                digest.update(buffer, 0, size)
            }
        }
        logger.lifecycle("ABYSSAL_REOBF_JAR_SHA256 {}", HexFormat.of().formatHex(digest.digest()))
    }
}
val parallelIsolationContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_parallel_isolation.py")
}
val dependencyVerificationContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_dependency_verification.py")
}
val scriptContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_runtime_log.py")
}
val completenessContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_completeness.py")
}
val startupDiagnosticContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_startup_diagnostics.py")
}
val restartContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_restart.py")
}
val clientReviewContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_client_review.py")
}
val generationCorpusContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_generation_corpus.py")
}
val traversalContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_traversal.py")
}
val verifyCoverage by tasks.registering(Exec::class) {
    group="verification"
    commandLine("python3", "-B", "scripts/check_completeness.py")
}
val evidenceRetentionContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_evidence_retention.py")
}
val authoredPaletteContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.AuthoredPaletteContracts")
}
// Standalone mains are not discovered by Gradle's Test task.
val fixtureUnits = listOf("FixtureCellsTest", "FixtureTemplateBoundsUnit", "MetropolisScenesUnit", "WalkTransitionsTest").map { program ->
    tasks.register<JavaExec>("run$program") {
        dependsOn(tasks.testClasses)
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass.set("com.goodcontent.underwatercity.$program")
    }
}
val metropolisScriptContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "-m", "unittest", "discover", "-s", "scripts", "-p", "test_metropolis_*.py")
}
val paletteDependencyContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "palette/test_runtime_dependencies.py")
}
tasks.register("verifyFast") { group="verification"; dependsOn("classes", ":planner:check", parallelIsolationContracts, dependencyVerificationContracts, scriptContracts, completenessContracts, startupDiagnosticContracts, restartContracts, clientReviewContracts, generationCorpusContracts, traversalContracts, evidenceRetentionContracts, authoredPaletteContracts, fixtureUnits, metropolisScriptContracts, paletteDependencyContracts) }
tasks.register<Exec>("canonicalPackageContracts") {
    group="verification"
    dependsOn("reobfJar")
    commandLine("python3", "-B", "scripts/verify_canonical_package.py", tasks.named<Jar>("jar").get().archiveFile.get().asFile.absolutePath)
}
abstract class RuntimeLease : BuildService<BuildServiceParameters.None>, AutoCloseable {
    private var channel: FileChannel? = null
    private var lock: FileLock? = null

    fun acquire(root: File) {
        val candidate = FileChannel.open(root.resolve(".abyssal-run.lock").toPath(),
            StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)
        try {
            lock = candidate.tryLock() ?: throw GradleException("ABYSSAL_WORK_ROOT is in use: $root; choose a new owned root")
            channel = candidate
        } catch (failure: Throwable) {
            candidate.close()
            throw failure
        }
    }

    override fun close() {
        try { lock?.close() } finally { channel?.close() }
    }
}

val runtimeLease = gradle.sharedServices.registerIfAbsent("abyssalRuntimeLease", RuntimeLease::class.java) {}
val targetsByTask = mapOf("runClient" to "client", "prepareRunClient" to "client",
    "runServer" to "server", "prepareRunServer" to "server", "runGameTestServer" to "gametest",
    "prepareRunGameTestServer" to "gametest")
val prepareHarness by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/prepare_harness.py", profile, restartPhase, fixtureSeed, paletteProfile)
    usesService(runtimeLease)
}
tasks.matching { it.name in targetsByTask }.configureEach {
    dependsOn(prepareHarness)
    usesService(runtimeLease)
}
gradle.taskGraph.whenReady {
    val names = allTasks.filter { it.project == project }.map { it.name }.toSet()
    if (names.any { it in setOf("verifyWorld", "verifyFull", "verifyMetropolis") }) {
        require(profile != "core") { "Native verification requires -Pprofile=structural or visual" }
        require("runGameTestServer" in names) { "Native verification cannot skip its GameTest server" }
    }
    if ("verifyMetropolis" in names) {
        require(metropolisScenario != "none") { "verifyMetropolis requires an explicit metropolisScenario before any native task runs" }
    }
    if ("prepareHarness" in names || names.any { it in targetsByTask }) {
        require("prepareHarness" in names) { "Native fixtures cannot skip preparation" }
        val selected = names.mapNotNull(targetsByTask::get).toSet()
        require(selected.size <= 1) { "Select only one native fixture target per invocation: $selected" }
        val target = selected.singleOrNull()
        val requested = providers.environmentVariable("ABYSSAL_PREPARE_TARGET").orNull
        require(target == null || requested == null || requested == target) {
            "ABYSSAL_PREPARE_TARGET=$requested disagrees with resolved native fixture target $target"
        }
        prepareHarness.get().environment("ABYSSAL_PREPARE_TARGET", target ?: requested ?: "all")
        // Hold from before preparation until all native witnesses finish, including
        // failure paths and direct Gradle invocations outside the wrapper.
        if (!gradle.startParameter.isDryRun) runtimeLease.get().acquire(workRoot)
    }
}
tasks.register("verifyWorld") {
    group="verification"
    doFirst { require(profile != "core") { "verifyWorld requires -Pprofile=structural or visual; native physics cannot be waived" } }
    dependsOn("runGameTestServer")
    doLast {
        val log=workRoot.resolve("gametest/$profile/logs/latest.log")
        val scenario=if(metropolisScenario=="none") "structure" else metropolisScenario
        providers.exec {
            commandLine("python3", "-B", "scripts/verify_metropolis.py", log.absolutePath,
                "--scenario", scenario, "--seed", fixtureSeed, "--palette-profile", paletteProfile, "--task-witness-only")
        }.result.get().assertNormalExitValue()
    }
}
tasks.register("verifyMetropolis") {
    group="verification"
    description="Exact v12 native scenario only; forced fixture does not prove ordinary loading"
    dependsOn("runGameTestServer")
    // Bootstrap has no candidate chunks: a separate loaded-registry/copy-seed gate.
    if(metropolisScenario!="bootstrap") dependsOn("verifyFast")
    doFirst { require(metropolisScenario!="none") { "Explicit metropolisScenario required" } }
    doLast {
        providers.exec {
            commandLine("python3", "-B", "scripts/verify_metropolis.py", workRoot.resolve("gametest/$profile/logs/latest.log").absolutePath,
                "--scenario", metropolisScenario, "--seed", fixtureSeed, "--palette-profile", paletteProfile, "--task-witness-only")
        }.result.get().assertNormalExitValue()
    }
}
tasks.matching { it.name=="runGameTestServer" }.configureEach { mustRunAfter("verifyFast") }
val toolingContracts by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/test_tooling.py")
}
tasks.register("verifyGeneration") {
    group="verification"
    description="Generation-only build and pure contracts; NOT native, traversal, visual or gameplay acceptance"
    dependsOn("verifyFast", "jar", toolingContracts, "canonicalPackageContracts")
}
tasks.register("verifyFull") {
    group="verification"; dependsOn("verifyFast", "verifyWorld", verifyCoverage)
    // Keep this fail-closed until complete, identity-bound orchestration exists.
    // Neither source coverage nor an intermediate native slice grants review readiness.
    doLast { throw GradleException("Integrated verification orchestration incomplete. Human review is final, not an intermediate blocker; continue implementation.") }
}
