plugins {
  id("net.fabricmc.fabric-loom")
  id("me.modmuss50.mod-publish-plugin")
}

fun prop(name: String): String = sc.properties[name]

version = "${prop("mod.version")}+${sc.properties.getOrNull("mod.mc_label") ?: sc.current.version}"
base.archivesName = prop("mod.id")

val requiredJava = prop("deps.java").toInt()
java {
  withSourcesJar()
  toolchain.languageVersion = JavaLanguageVersion.of(requiredJava)
}
tasks.withType<JavaCompile>().configureEach {
  options.release = requiredJava
}

dependencies {
  minecraft("com.mojang:minecraft:${sc.current.version}")
  implementation("net.fabricmc:fabric-loader:${prop("deps.fabric_loader")}")
}

loom {
  fabricModJsonPath = rootProject.file("src/main/resources/fabric.mod.json")
  runs.configureEach {
    displayName.set("Fabric ${name.replaceFirstChar(Char::uppercase)} - ${sc.current.version}")
    appendProjectPathToDisplayName.set(false)
    generateRunConfig = true
    preferGradleTask = true
    runDirectory = rootProject.file("run/fabric/${sc.current.version}")
  }
}

tasks.processResources {
  val modFields = listOf(
    "id", "name", "version", "description", "authors", "license", "homepage", "sources", "issues",
    "discord", "icon", "banner", "background", "mixins", "environment"
  )
  val props = modFields.associateWith { prop("mod.$it") } + mapOf(
    "neoforge_side" to prop("mod.environment").uppercase(),
    "fabric_minecraft" to prop("mod.fabric_compat"),
    "neoforge_minecraft" to prop("mod.neo_minecraft_compat"),
    "neoforge" to prop("mod.neo_compat"),
    "fabric_loader" to prop("deps.fabric_loader"),
    "java" to requiredJava
  )
  inputs.properties(props)
  filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml", "*.mixins.json")) { expand(props) }
}
