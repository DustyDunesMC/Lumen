plugins {
    id("lumen.java-conventions")
    application
}

dependencies {
    implementation(project(":lumen-minestom"))
    implementation(project(":lumen-scripts"))
    implementation(libs.minestom)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.logback)
}

application {
    mainClass = "net.dustydunes.lumen.examples.DemoServer"
    applicationDefaultJvmArgs = listOf("-Dminestom.new-socket-write-lock=true", "-Djava.awt.headless=true")
}

tasks.named<JavaExec>("run") {
    workingDir = layout.projectDirectory.dir("run").asFile
    doFirst { workingDir.mkdirs() }
}
