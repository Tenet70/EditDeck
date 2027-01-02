plugins {
    java
    id("com.gradleup.shadow") version "8.3.5"
}

group = "com.editdeck"
version = "1.4.0"

val generatedBuildInfoDir = layout.buildDirectory.dir("generated/sources/buildInfo/java/main")
val generateBuildInfo by tasks.registering {
    val outputFile = generatedBuildInfoDir.map {
        it.file("com/editdeck/proxy/velocity/VelocityBuildInfo.java")
    }
    inputs.property("version", project.version)
    outputs.file(outputFile)
    doLast {
        val file = outputFile.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.editdeck.proxy.velocity;

            public final class VelocityBuildInfo {
                public static final String VERSION = "${project.version}";

                private VelocityBuildInfo() {
                }
            }
            """.trimIndent() + "\n"
        )
    }
}

sourceSets.main {
    java.srcDir(generatedBuildInfoDir)
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.enginehub.org/repo/")
    maven("https://maven.playpro.com/")
    maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.3.9") {
        exclude(group = "com.google.guava", module = "guava")
        exclude(group = "com.google.code.gson", module = "gson")
        exclude(group = "it.unimi.dsi", module = "fastutil")
    }
    compileOnly("com.sk89q.worldguard:worldguard-bukkit:7.0.12") {
        exclude(group = "com.google.guava", module = "guava")
        exclude(group = "com.google.code.gson", module = "gson")
        exclude(group = "it.unimi.dsi", module = "fastutil")
    }
    compileOnly("com.intellectualsites.plotsquared:plotsquared-core:7.3.10")
    compileOnly("com.intellectualsites.plotsquared:plotsquared-bukkit:7.3.10")
    compileOnly("net.coreprotect:coreprotect:22.4")
    compileOnly("com.github.TechFortress:GriefPrevention:16.18.4")
    compileOnly("me.clip:placeholderapi:2.11.6")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") {
        exclude(group = "org.bukkit", module = "bukkit")
    }
    compileOnly("net.md-5:bungeecord-api:1.21-R0.4") {
        exclude(group = "com.google.guava", module = "guava")
        exclude(group = "com.google.code.gson", module = "gson")
    }
    compileOnly("com.velocitypowered:velocity-api:3.4.0-SNAPSHOT")
    implementation("org.bstats:bstats-bukkit:3.1.0")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks {
    withType<JavaCompile>().configureEach {
        dependsOn(generateBuildInfo)
        options.encoding = "UTF-8"
        options.release.set(21)
        val javacHome = providers.gradleProperty("javacHome").orNull
        if (javacHome != null) {
            options.isFork = true
            options.forkOptions.javaHome = file(javacHome)
        }
    }

    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching(listOf("plugin.yml", "bungee.yml", "velocity-plugin.json")) {
            expand(props)
        }
    }

    shadowJar {
        archiveBaseName.set("EditDeck")
        archiveVersion.set(project.version.toString())
        archiveClassifier.set("")
        relocate("org.bstats", "com.editdeck.bstats")
    }

    build {
        dependsOn(shadowJar)
    }
}
