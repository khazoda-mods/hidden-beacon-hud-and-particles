import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import me.modmuss50.mpp.ModPublishExtension
import me.modmuss50.mpp.PublishModTask
import me.modmuss50.mpp.ReleaseType
import me.modmuss50.mpp.platforms.modrinth.ModrinthEnvironment

plugins {
  id("net.fabricmc.fabric-loom") version "1.20.2" apply false
  id("me.modmuss50.mod-publish-plugin") version "2.2.1" apply false
}

stonecutter active file(".sc_active_version")

stonecutter parameters { properties { tags(current.version) } }

tasks.register<Sync>("buildAll") {
  group = "build"
  description = "Builds and collects release and source jars for every supported Minecraft version"
  for (node in stonecutter.tree.nodes) {
    val target = node.project
    dependsOn("${target.path}:build")
    from(target.tasks.withType<Jar>().named { it == "jar" || it == "sourcesJar" })
  }
  // remove stale jars when all builds are up to date
  outputs.upToDateWhen { false }
  into(layout.buildDirectory.dir("libs/${stonecutter.properties["mod.version"]}"))
}

// Publishing
val availableVersions = stonecutter.tree.versions.map { it.version }.toSet()
val publishVersions = when (val requestedVersions = providers.gradleProperty("publishVersions").getOrElse("").trim()) {
  "" -> emptySet()
  "all" -> availableVersions
  else -> requestedVersions.split(',').map(String::trim).toSet()
}
val publishProjects = stonecutter.tree.versions.filter { it.version in publishVersions }.map { it.project }
val curseForgeEnabled = providers.gradleProperty("publishCurseForge").getOrElse("true").toBooleanStrictOrNull()
val modrinthEnabled = providers.gradleProperty("publishModrinth").getOrElse("true").toBooleanStrictOrNull()
val preview = providers.gradleProperty("publishDryRun").orElse("true")
val releaseNotes = providers.fileContents(layout.projectDirectory.file("PUBLISH_CHANGELOG.md")).asText
val releaseType = providers.gradleProperty("releaseType").orElse("STABLE").map { ReleaseType.of(it) }

val buildSelected = tasks.register("buildSelected") {
  group = "build"
  description = "Builds the selected publishing versions"
  dependsOn(provider {
    require(publishVersions.isNotEmpty() && publishVersions.none(String::isEmpty)) { "Select Minecraft versions as csv or enter 'all'" }
    require(availableVersions.containsAll(publishVersions)) {
      "Unknown Minecraft versions: ${publishVersions - availableVersions}. Available: $availableVersions"
    }
    publishProjects.map { ":$it:build" }
  })
}

// check platform selections for publishing tasks
val checkedBuild = provider {
  require(curseForgeEnabled != null && modrinthEnabled != null) { "publishCurseForge and publishModrinth must be true or false." }
  require(curseForgeEnabled || modrinthEnabled) { "Select CurseForge, Modrinth or both." }
  buildSelected
}

tasks.register("publishMods") {
  description = "Publishes the selected versions to the enabled platforms"
  group = "publishing"
  dependsOn(checkedBuild)
  dependsOn(publishProjects.map { ":$it:publishMods" })
}

subprojects {
  pluginManager.withPlugin("me.modmuss50.mod-publish-plugin") {
    tasks.named("publishMods") { dependsOn(checkedBuild) }
    if (project.name !in publishProjects) return@withPlugin

    val sc = extensions.getByType<StonecutterBuildExtension>()
    val releases = sc.properties.raw("mod.mc_releases").asList().map { it.toString() }

    extensions.configure<ModPublishExtension> {
      file.set(tasks.named<Jar>("jar").flatMap { it.archiveFile })
      displayName.set(version)
      changelog.set(releaseNotes)
      type.set(releaseType)
      dryRun.set(preview.map(String::toBooleanStrict))
      modLoaders.addAll("fabric", "neoforge")

      if (modrinthEnabled == true) {
        modrinth {
          projectId.set(sc.properties["mod.modrinth_id"])
          if (preview.get() == "false") accessToken.set(providers.environmentVariable("MODRINTH_TOKEN"))
          minecraftVersions.addAll(releases)
          environment.set(ModrinthEnvironment.CLIENT_ONLY)
        }
      }
      if (curseForgeEnabled == true) {
        curseforge {
          projectId.set(sc.properties["mod.curseforge_id"])
          if (preview.get() == "false") accessToken.set(providers.environmentVariable("CURSEFORGE_API_KEY"))
          minecraftVersions.addAll(releases)
          javaVersions.add(JavaVersion.toVersion(sc.properties["deps.java"]))
          client.set(true)
        }
      }
    }

    tasks.withType<PublishModTask>().configureEach {
      require(releases.isNotEmpty() && releases.none(String::isBlank) && releases.distinct().size == releases.size) {
        "Invalid mod.mc_releases for ${sc.current.version}: $releases"
      }
      platform.type.finalizeValue()
      require(platform.changelog.get().isNotBlank()) { "Add release notes to PUBLISH_CHANGELOG.md before publishing." }
      if (preview.get() == "false") require(!platform.accessToken.orNull.isNullOrBlank()) { "Missing token for $name." }
      // uploads must wait on all builds completing
      dependsOn(checkedBuild)
      mustRunAfter(publishProjects.takeWhile { it != project.name }.map { ":$it:$name" })
    }
  }
}
