plugins {
    `java-library`
    id("net.minecraftforge.gradle") version "[6.0,6.2)"
}

stonecutter {
    const("neoforge", false)
    const("forge", true)
}

version = "${property("mod_version")}+${stonecutter.current.version}"
group = property("mod_group") as String
base.archivesName.set("switchboard")

java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

minecraft {
    mappings("official", "1.20.1")

    runs {
        create("client") {
            workingDirectory(project.file("run"))
            property("switchboard.demo", "true")
            mods {
                create(property("mod_id") as String) {
                    source(sourceSets.main.get())
                }
            }
        }
        create("server") {
            workingDirectory(project.file("run"))
            mods {
                create(property("mod_id") as String) {
                    source(sourceSets.main.get())
                }
            }
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    "minecraft"("net.minecraftforge:forge:1.20.1-47.3.0")
    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.10.1")
}

tasks.test {
    useJUnitPlatform()
    // Fail fast instead of hanging: every test gets 10 seconds unless it says otherwise.
    systemProperty("junit.jupiter.execution.timeout.default", "10 s")
    systemProperty("switchboard.classes", sourceSets.main.get().output.classesDirs.asPath)
}

tasks.register<Jar>("apiJar") {
    group = "build"
    description = "Packages only com.aetherianartificer.switchboard.api.v1 for consumers to compile against."
    archiveBaseName.set("switchboard-api")
    archiveClassifier.set("v1")
    from(sourceSets.main.get().output) { include("com/aetherianartificer/switchboard/api/v1/**") }
    from(sourceSets.main.get().allSource) { include("com/aetherianartificer/switchboard/api/v1/**") }
    dependsOn(tasks.named("classes"))
}

layout.buildDirectory.set(file("${rootProject.projectDir}/.cache/build-1.20.1-forge"))

tasks.withType<ProcessResources> {
    val replaceProperties = mapOf("version" to project.version)
    inputs.properties(replaceProperties)
    filesMatching("META-INF/mods.toml") {
        expand(replaceProperties)
    }
    exclude("META-INF/neoforge.mods.toml")
    filesMatching("pack.mcmeta") {
        filter { it.replace("\"pack_format\": 34", "\"pack_format\": 15") }
    }
}

tasks.named<Jar>("jar") {
    finalizedBy("reobfJar")
}

// Sources are UTF-8 (the side list uses check and dot marks); Windows would otherwise read them as cp1252.
tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}
