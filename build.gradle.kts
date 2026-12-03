plugins {
    `java-library`
    id("net.neoforged.moddev") version "2.0.147"
}

stonecutter {
    const("neoforge", true)
    const("forge", false)
}

version = "${property("mod_version")}+${stonecutter.current.version}"
group = property("mod_group") as String
base.archivesName.set("switchboard")

java.toolchain.languageVersion.set(JavaLanguageVersion.of(21))

neoForge {
    version = property("neoforge_version").toString()

    runs {
        register("client") {
            client()
            gameDirectory = rootProject.file("run")
            // Stand-in stages for the collection, so the wizard has something to show.
            systemProperty("switchboard.demo", "true")
        }
        register("server") {
            server()
            gameDirectory = rootProject.file("run")
        }
        // Straight into a fresh world with the demo stages: gradlew :1.21.1-neoforge:runDemo.
        register("demo") {
            client()
            gameDirectory = rootProject.file("run")
            systemProperty("switchboard.demo", "true")
            systemProperty("switchboard.autoworld", "true")
        }
        // The same, walking the wizard by itself, saving run/screenshots/switchboard-*.png, then quitting.
        // Gives up and quits after 20 s without a shot or 75 s in all, logging where it stopped.
        register("demoShots") {
            client()
            gameDirectory = rootProject.file("run")
            systemProperty("switchboard.demo", "true")
            systemProperty("switchboard.shots", "true")
        }
    }

    mods {
        register(property("mod_id") as String) {
            sourceSet(sourceSets.main.get())
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.10.1")
}

tasks.test {
    useJUnitPlatform()
    // Fail fast instead of hanging: every test gets 10 seconds unless it says otherwise.
    systemProperty("junit.jupiter.execution.timeout.default", "10 s")
    // ApiV1IsolationTest reads the compiled api/v1 classes for anything that leaks.
    systemProperty("switchboard.classes", sourceSets.main.get().output.classesDirs.asPath)
}

// The public API alone, for other mods to compile against (compileOnly). At runtime they ship the full jar in jar.
tasks.register<Jar>("apiJar") {
    group = "build"
    description = "Packages only com.aetherianartificer.switchboard.api.v1 for consumers to compile against."
    archiveBaseName.set("switchboard-api")
    archiveClassifier.set("v1")
    from(sourceSets.main.get().output) { include("com/aetherianartificer/switchboard/api/v1/**") }
    from(sourceSets.main.get().allSource) { include("com/aetherianartificer/switchboard/api/v1/**") }
    dependsOn(tasks.named("classes"))
}

layout.buildDirectory.set(file("${rootProject.projectDir}/.cache/build-1.21.1-neoforge"))

tasks.withType<ProcessResources> {
    val replaceProperties = mapOf("version" to project.version)
    inputs.properties(replaceProperties)
    filesMatching("META-INF/neoforge.mods.toml") {
        expand(replaceProperties)
    }
    exclude("META-INF/mods.toml")
}

// Sources are UTF-8 (the side list uses check and dot marks); Windows would otherwise read them as cp1252.
tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}
