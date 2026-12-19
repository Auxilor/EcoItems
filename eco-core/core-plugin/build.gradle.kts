import wiki.ecohub.gradle.modules.EcoModulesExtension

apply(plugin = "wiki.ecohub.eco-modules")

group = "wiki.ecohub"
version = rootProject.version

val freeVersion = rootProject.hasProperty("free")
val buildConfigDir = layout.buildDirectory.dir("generated/buildconfig")

sourceSets {
    main {
        kotlin.srcDir(buildConfigDir)
    }
}

if (!freeVersion) {
    sourceSets.main {
        kotlin.srcDir("src/paid/kotlin")
        resources.srcDir("src/paid/resources")
    }
}

val generateBuildConfig by tasks.registering {
    outputs.dir(buildConfigDir)
    inputs.property("freeVersion", freeVersion)
    doFirst {
        val file = buildConfigDir.get().file("wiki/ecohub/ecoitems/BuildConfig.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package wiki.ecohub.ecoitems

            object BuildConfig {
                const val FREE_VERSION = $freeVersion
            }
            """.trimIndent()
        )
    }
}

dependencies {
    api(project(":eco-core:core-api"))

    compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
    compileOnly("com.sk89q.worldguard:worldguard-bukkit:7.0.9") {
        exclude(group = "org.spigotmc")
    }
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.3.0") {
        exclude(group = "org.spigotmc")
    }
    compileOnly("com.ticxo.modelengine:ModelEngine:R4.0.4")
    compileOnly("io.github.toxicity188:bettermodel-bukkit-api:2.2.0") {
        exclude("*", "kotlin-stdlib")
    }

    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testImplementation("io.mockk:mockk:1.14.12")
    testRuntimeOnly("com.github.ben-manes.caffeine:caffeine:3.2.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

configure<EcoModulesExtension> {
    use("menus", "recipe", "effects-system", "datapack")
}

configurations.testImplementation.get().extendsFrom(configurations.compileOnly.get())

tasks {
    compileKotlin {
        dependsOn(generateBuildConfig)
    }

    test {
        useJUnitPlatform()
    }
}

publishing {
    publications {
        create<MavenPublication>("shadow") {
            from(components["java"])
            artifactId = if (freeVersion) {
                "${rootProject.name}-Free"
            } else {
                rootProject.name
            }
        }
    }

    publishing {
        repositories {
            maven {
                name = "Auxilor"
                url = uri("https://repo.auxilor.io/repository/maven-releases/")
                credentials {
                    username = System.getenv("MAVEN_USERNAME")
                    password = System.getenv("MAVEN_PASSWORD")
                }
            }
        }
    }
}
