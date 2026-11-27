plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "26.3" /* [SC] DO NOT EDIT */

tasks.register("buildAllVersions") {
    group = "build"
    description = "Builds JARs for all configured Minecraft versions."
    dependsOn(stonecutter.versions.map { ":${it.project}:build" })
}
