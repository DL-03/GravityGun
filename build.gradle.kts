import java.io.File

plugins {
    id("java-library")
    id("com.gradleup.shadow") version "9.4.2"
    id("xyz.jpenilla.run-paper") version "3.0.2"
}

group = "me.dl"
version = "0.5.0"

val langVersion = "v1"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    implementation("org.bstats:bstats-bukkit:3.2.1")

    testImplementation(platform("org.junit:junit-bom:5.10.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.yaml:snakeyaml:2.2")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.shadowJar {
    configurations = project.configurations.runtimeClasspath.map { setOf(it) }

    // Relocate bStats into the plugin's package to avoid conflicts with other
    // plugins using bStats
    relocate("org.bstats", project.group.toString())
}

tasks {
    test {
        useJUnitPlatform()

        // The project can live on an NTFS/FUSE mount where an idle Gradle daemon
        // keeps test binary results open; deleting that directory then fails.
        // Keep only these internal binary results on a native temporary disk.
        binaryResultsDirectory.set(
            layout.dir(providers.provider {
                File(System.getProperty("java.io.tmpdir"), "gravity-gun-test-results")
            })
        )

        testLogging {
            events("passed", "skipped", "failed")
            showStandardStreams = true
        }
        systemProperty(
            "gravitygun.latestVersion",
            providers.gradleProperty("gravitygun.latestVersion").getOrElse("")
        )
    }

    runServer {
        minecraftVersion("1.21.11")
        jvmArgs("-Xms2G", "-Xmx2G")
    }

    processResources {
        val props = mapOf("version" to project.version)
        filesMatching("paper-plugin.yml") {
            expand(props)
        }

        from("langs/$langVersion") {
            into("langs")
            include("*.yml")
        }
    }
}