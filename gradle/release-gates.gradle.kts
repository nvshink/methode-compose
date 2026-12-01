import org.gradle.api.publish.PublishingExtension
import org.gradle.api.tasks.GradleBuild

val releaseVersion = providers.gradleProperty("methodeVersion").orElse("0.1.0-preview")
val publicationRepository = layout.buildDirectory.dir("release-smoke-repository")

val publishedEditorModules = listOf(
    ":library:methode-editor-core",
    ":library:methode-editor-compose",
    ":library:methode-editor-format-json",
    ":library:methode-editor-format-text",
    ":library:methode-editor-format-markdown",
)

publishedEditorModules.forEach { modulePath ->
    val module = project(modulePath)
    module.apply(plugin = "maven-publish")
    module.group = "dev.methode"
    module.version = releaseVersion.get()
    module.extensions.configure<PublishingExtension> {
        repositories {
            maven {
                name = "releaseSmoke"
                url = module.uri(publicationRepository.get().asFile)
            }
        }
    }
}

val commonCoreTests = tasks.register("commonCoreTests") {
    group = "verification"
    description = "Runs the common editor, format, and Compose state contract tests on JVM."
    dependsOn(
        publishedEditorModules.map { "$it:jvmTest" } +
            ":library:methode-editor-testing:jvmTest",
    )
}

val targetCompilation = tasks.register("targetCompilation") {
    group = "verification"
    description = "Compiles the published sample on Android, Desktop, Wasm, and iOS targets."
    dependsOn(
        ":samples:androidApp:compileDebugKotlin",
        ":samples:composeApp:compileKotlinDesktop",
        ":samples:composeApp:compileKotlinWasmJs",
        ":samples:composeApp:compileKotlinIosArm64",
    )
}

val publicationSmoke = tasks.register("publicationSmoke") {
    group = "verification"
    description = "Publishes editor artifacts to a disposable local Maven repository and checks metadata."
    notCompatibleWithConfigurationCache("The smoke repository is an ephemeral release-gate output.")
    dependsOn(publishedEditorModules.map { "$it:publishAllPublicationsToReleaseSmokeRepository" })
    doLast {
        val repository = publicationRepository.get().asFile
        check(repository.isDirectory) { "Publication repository was not created: $repository" }
        val files = repository.walkTopDown().filter(File::isFile).toList()
        val version = releaseVersion.get()
        val missing = publishedEditorModules.map { it.substringAfterLast(':') }.filter { artifact ->
            files.none { it.name == "$artifact-$version.pom" } ||
                files.none { it.name == "$artifact-$version.module" }
        }
        check(missing.isEmpty()) { "Missing publication metadata for: ${missing.joinToString()}" }
    }
}

val externalConsumerSmoke = tasks.register<GradleBuild>("externalConsumerSmoke") {
    group = "verification"
    description = "Compiles an independent KMP consumer against the local publications on every target."
    dependsOn(publicationSmoke)
    dir = rootProject.file("release/consumer")
    tasks = listOf("externalConsumerSmoke")
    startParameter.projectProperties = mapOf(
        "releaseRepo" to publicationRepository.get().asFile.absolutePath,
        "methodeVersion" to releaseVersion.get(),
    )
}

tasks.register("releaseGates") {
    group = "verification"
    description = "Runs the automated gates required before 0.1.0-preview."
    dependsOn(commonCoreTests, targetCompilation, externalConsumerSmoke)
}
