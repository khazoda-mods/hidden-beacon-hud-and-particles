pluginManagement {
  repositories {
    mavenCentral()
    gradlePluginPortal()
    maven("https://maven.fabricmc.net/")
    maven("https://maven.neoforged.net/releases/")
    maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
  }
}

plugins {
  id("dev.kikugie.stonecutter") version "0.9.7"
}

stonecutter {
  create(rootProject) {
    versions("26.1", "26.2", "26.3", "26.4")
    vcsVersion = "26.1"
  }
}

rootProject.name = "hbhap"

if (providers.gradleProperty("neoforge").isPresent || System.getProperty("idea.sync.active").toBoolean()) {
  include(":neoforge")
  project(":neoforge").projectDir = file("dev/neoforge")
}
