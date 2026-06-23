plugins {
    kotlin("jvm") version "1.9.23"
    kotlin("plugin.serialization") version "1.9.23"
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

group = "me.clan"
version = "1.4.0"

// Build with:  .\gradlew.bat build              → Paper JAR (default)
//              .\gradlew.bat build -Ptarget=spigot → Spigot JAR
val buildTarget = (project.findProperty("target") as? String) ?: "paper"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://repo.lucko.me/")
}

dependencies {
    if (buildTarget == "spigot") {
        compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")
    } else {
        compileOnly("io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT")
    }
    compileOnly("me.lucko:spark-api:0.1-SNAPSHOT")
    implementation(kotlin("stdlib"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
}

sourceSets {
    main {
        kotlin {
            // Shared code + platform-specific source dir (paper/ or spigot/)
            srcDirs("src/main/kotlin", "src/$buildTarget/kotlin")
        }
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks {
    withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        kotlinOptions.jvmTarget = "21"
    }
    processResources {
        filesMatching("plugin.yml") {
            expand(mapOf("version" to project.version))
        }
    }
    shadowJar {
        archiveClassifier.set("")
        archiveFileName.set("clanme-plugin-${buildTarget}-${project.version}.jar")
    }
    build {
        dependsOn(shadowJar)
    }
}
