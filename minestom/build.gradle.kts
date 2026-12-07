plugins {
    id("lumen.library-conventions")
}

dependencies {
    api(project(":lumen-core"))
    compileOnly(libs.minestom)
    implementation(libs.slf4j.api)
    compileOnly(libs.jetbrains.annotations)

    testImplementation(libs.minestom)
    testImplementation(libs.minestom.testing)
}

tasks.test {
    maxHeapSize = "2g"
    workingDir = rootProject.projectDir
    systemProperty("minestom.inside-test", "true")
}

tasks.register<JavaExec>("tileBench") {
    group = "lumen"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "net.dustydunes.lumen.send.TileBench"
    workingDir = rootProject.projectDir
    val page = providers.gradleProperty("page").orElse("core/src/test/resources/scroll/long.html").get()
    args = listOf(rootProject.file(page).absolutePath)
    systemProperty("java.awt.headless", "true")
    systemProperty("runs", providers.gradleProperty("runs").orElse("5").get())
    systemProperty("notches", providers.gradleProperty("notches").orElse("12").get())
    maxHeapSize = "2g"
}
