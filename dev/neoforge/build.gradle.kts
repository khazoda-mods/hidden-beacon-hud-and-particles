import org.gradle.plugins.ide.idea.model.IdeaModel
import org.jetbrains.gradle.ext.Gradle as GradleRun
import org.jetbrains.gradle.ext.IdeaExtPlugin
import org.jetbrains.gradle.ext.runConfigurations
import org.jetbrains.gradle.ext.settings

plugins {
  id("net.neoforged.moddev") version "2.0.151"
}

val controller = rootProject.extensions.getByType<dev.kikugie.stonecutter.controller.StonecutterControllerExtension>()
val versions = controller.tree.versions.map { it.version }
val minecraft = providers.gradleProperty("neoforge").orNull.orEmpty().ifBlank { (controller.active ?: controller.vcsVersion).version }

require(minecraft in versions) {
  "Invalid NeoForge test version: $minecraft"
}
val target = evaluationDependsOn(":$minecraft")
val sc = target.extensions.getByType<dev.kikugie.stonecutter.build.StonecutterBuildExtension>()
fun prop(name: String): String = sc.properties[name]
val universalJar = target.tasks.named<Jar>("jar").flatMap { it.archiveFile }

java.toolchain.languageVersion = JavaLanguageVersion.of(prop("deps.java").toInt())

dependencies {
  runtimeOnly(files(universalJar))
}

neoForge {
  version = prop("deps.neo_loader")
  runs {
    register("client") {
      client()
      gameDirectory = rootProject.file("run/neoforge/$minecraft")
      disableIdeRun()
    }
  }
}

rootProject.plugins.withType<IdeaExtPlugin> {
  rootProject.the<IdeaModel>().project.settings.runConfigurations {
    for (version in versions) {
      create<GradleRun>("NeoForge Client - $version") {
        setProject(rootProject)
        taskNames = listOf(":neoforge:runClient")
        scriptParameters = "-Pneoforge=$version"
      }
    }
  }
}
