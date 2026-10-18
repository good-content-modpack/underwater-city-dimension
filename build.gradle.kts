plugins {
    id("net.minecraftforge.gradle") version "6.0.54"
    java
}
group = "com.bettercontent"
version = "0.1.0"
base { archivesName.set("better-abyssal-city") }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
// Include the pure core in the development mod source set as well as the distributable jar.
// Forge's secure mod class loader does not treat an arbitrary project jar as mod code.
sourceSets.main { java.srcDir("planner/src/main/java") }
repositories { mavenCentral(); maven("https://maven.minecraftforge.net"); maven("https://www.cursemaven.com") }
val profile = providers.gradleProperty("profile").getOrElse("core")
require(profile in listOf("core", "structural", "visual")) { "Unknown dependency profile" }
if(gradle.startParameter.taskNames.any { it.substringAfterLast(':') in listOf("verifyWorld", "verifyFull") })
    require(profile != "core") { "Native verification requires -Pprofile=structural or visual" }
val fixtureSeed=providers.gradleProperty("fixtureSeed").getOrElse("7182").also { it.toLong() }
val restartPhase=providers.gradleProperty("restartPhase").getOrElse("none")
require(restartPhase in listOf("none","write","read")) { "Unknown restart phase" }
val emptyFixture=providers.gradleProperty("emptyFixture").getOrElse("false").toBooleanStrict()
require(!emptyFixture||restartPhase=="none") { "Empty traversal fixture cannot consume a restart world" }
val clientReview=providers.gradleProperty("clientReview").getOrElse("false").toBooleanStrict()
val clientTraversal=providers.gradleProperty("clientTraversal").getOrElse("false").toBooleanStrict()
require(!(clientTraversal&&clientReview)) { "Normal movement cannot share spectator camera fixtures" }
val runRoot = file("/home/dev/workspace_artifacts/reviews/abyssal-mvp/runtime/$profile")
minecraft {
    mappings("official", "1.20.1")
    accessTransformer(file("src/main/resources/META-INF/accesstransformer.cfg"))
    copyIdeResources = true
    runs {
        configureEach {
            workingDirectory(runRoot)
            jvmArgs("-Xmx4G", "-Djava.io.tmpdir=/home/dev/workspace_artifacts/reviews/abyssal-mvp/tmp")
            property("forge.logging.console.level", "info")
            property("terminal.jline", "false")
            property("terminal.ansi", "false")
            property("mixin.env.remapRefMap", "true")
            property("mixin.env.refMapRemappingFile", file("build/createSrgToMcp/output.srg").absolutePath)
            property("abyssal.harness", "true")
            mods { create("better_abyssal_city") { source(sourceSets.main.get()) } }
        }
        create("client") {
            if(clientTraversal) {
                property("abyssal.traversal", "true")
                property("jna.library.path", "/home/dev/workspace_artifacts/reviews/abyssal-mvp/native-deps/flite-runtime/lib")
                property("abyssal.traversal.output", "/home/dev/workspace_artifacts/reviews/abyssal-mvp/traversal-captures")
                args("--quickPlaySingleplayer", "traversal-world", "--width", "1280", "--height", "720")
            }
            if(clientReview) {
                property("abyssal.review", "true")
                property("jna.library.path", "/home/dev/workspace_artifacts/reviews/abyssal-mvp/native-deps/flite-runtime/lib")
                property("abyssal.review.output", "/home/dev/workspace_artifacts/reviews/abyssal-mvp/client-captures")
                args("--quickPlaySingleplayer", "review-world", "--width", "1280", "--height", "720")
            }
        }
        create("server") { arg("--nogui") }
        create("gameTestServer") {
            workingDirectory(file("/home/dev/workspace_artifacts/reviews/abyssal-mvp/gametest/$profile"))
            property("abyssal.restartPhase", restartPhase)
            property("abyssal.expectedSeed", fixtureSeed)
            property("abyssal.emptyFixture", emptyFixture.toString())
            property("forge.enableGameTest", "true")
            property("forge.gameTestServer", "true")
            property("forge.enabledGameTestNamespaces", "better_abyssal_city,minecraft")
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
tasks.named<Jar>("jar") {
    finalizedBy("reobfJar")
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
tasks.register("verifyFast") { group="verification"; dependsOn("classes", ":planner:check", dependencyVerificationContracts, scriptContracts, completenessContracts, startupDiagnosticContracts, restartContracts, clientReviewContracts, generationCorpusContracts, traversalContracts) }
val prepareHarness by tasks.registering(Exec::class) {
    commandLine("python3", "-B", "scripts/prepare_harness.py", profile, restartPhase, fixtureSeed)
}
tasks.matching { it.name.startsWith("prepareRun") }.configureEach { dependsOn(prepareHarness) }
tasks.register("verifyWorld") {
    group="verification"
    doFirst { require(profile != "core") { "verifyWorld requires -Pprofile=structural or visual; native physics cannot be waived" } }
    dependsOn("runGameTestServer")
    doLast {
        val log=file("/home/dev/workspace_artifacts/reviews/abyssal-mvp/gametest/$profile/logs/latest.log")
        val authoredScenario=if(emptyFixture) "generation.bootstrap" else if(restartPhase=="none") "generation.native" else "generation.restart"
        val expected=providers.exec {
            commandLine("python3", "-B", "scripts/scenario_contract.py", authoredScenario, "--count")
        }.standardOutput.asText.get().trim().toInt()
        require(expected>0) { "Authored native scenario must contain required tests" }
        val verification=providers.exec {
            commandLine("python3", "-B", "scripts/verify_runtime_log.py", log.absolutePath, "--expected-tests", expected.toString(), "--scenario", authoredScenario)
            isIgnoreExitValue=true
        }
        val verdict=verification.result.get()
        println(verification.standardOutput.asText.get())
        require(verdict.exitValue==0) { "Native assertions alone are insufficient: strict runtime log gate failed" }
    }
}
tasks.register("verifyFull") {
    group="verification"; dependsOn("verifyFast", "verifyWorld", verifyCoverage)
    // Keep this fail-closed until complete, identity-bound orchestration exists.
    // Neither source coverage nor an intermediate native slice grants review readiness.
    doLast { throw GradleException("Integrated verification orchestration incomplete. Human review is final, not an intermediate blocker; continue implementation.") }
}
