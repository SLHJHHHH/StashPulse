plugins {
    id("net.fabricmc.fabric-loom") version "1.19.6"
    kotlin("jvm") version "2.4.21"
}

val mcVersion = project.property("deps.minecraft") as String
val mcRange = project.property("mod.mc_range") as String
val modId = project.property("mod.id") as String
val modVersion = project.property("mod.version") as String
val modGroup = project.property("mod.group") as String
val loaderVersion = project.property("deps.fabric_loader") as String
val flkVersion = project.property("deps.fabric_kotlin") as String

version = "$modVersion+$mcVersion"
group = modGroup

base {
    archivesName.set(modId)
}

repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/")
    maven("https://maven.terraformersmc.com/releases/")
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    implementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    implementation("net.fabricmc:fabric-language-kotlin:${property("deps.fabric_kotlin")}")

    compileOnly("com.terraformersmc:modmenu:${property("deps.modmenu")}")
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
}

kotlin {
    jvmToolchain(25)
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "mc_range" to mcRange,
        "loader_version" to loaderVersion,
        "flk_version" to flkVersion,
    )
    inputs.properties(props)

    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

tasks.jar {
    from(rootProject.file("LICENSE")) {
        rename { "${it}_$modId" }
    }
}
