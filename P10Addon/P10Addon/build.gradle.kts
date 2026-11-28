plugins {
    id("fabric-loom") version "1.14-SNAPSHOT"
}

base { archivesName.set("p10-addon") }
version = property("mod_version") as String

repositories {
    maven("https://maven.meteordev.org/releases") { name = "Meteor Releases" }
    maven("https://maven.meteordev.org/snapshots") { name = "Meteor Snapshots" }
}

dependencies {
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    mappings("net.fabricmc:yarn:${property("yarn_mappings")}:v2")
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("meteordevelopment:meteor-client:${property("meteor_version")}")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks {
    processResources {
        val v = project.version
        inputs.property("version", v)
        filesMatching("fabric.mod.json") { expand("version" to v) }
    }
    withType<JavaCompile> { options.release.set(21) }
}
