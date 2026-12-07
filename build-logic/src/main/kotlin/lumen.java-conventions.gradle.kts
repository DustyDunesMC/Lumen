import java.time.Duration

plugins {
    java
}

group = "net.dustydunes.lumen"

val baseVersion = if (version == Project.DEFAULT_VERSION) "dev" else version.toString()
version = if (providers.gitDirty().get()) "$baseVersion-dirty" else baseVersion

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

val catalog = versionCatalogs.named("libs")
val lombok = catalog.findLibrary("lombok").get()

dependencies {
    compileOnly(lombok)
    annotationProcessor(lombok)
    testCompileOnly(lombok)
    testAnnotationProcessor(lombok)

    testImplementation(platform(catalog.findLibrary("junit-bom").get()))
    testImplementation(catalog.findLibrary("junit-jupiter").get())
    testRuntimeOnly(catalog.findLibrary("junit-launcher").get())
    testRuntimeOnly(catalog.findLibrary("slf4j-simple").get())
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed", "standard_error")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    systemProperty("java.awt.headless", "true")
    systemProperty("junit.jupiter.execution.timeout.default", "2 m")
    systemProperty("junit.jupiter.execution.timeout.thread.mode.default", "SEPARATE_THREAD")
    timeout = Duration.ofMinutes(15)
}

tasks.jar {
    manifest {
        attributes(
            "Implementation-Title" to project.name,
            "Implementation-Version" to project.version.toString(),
        )
    }
}
