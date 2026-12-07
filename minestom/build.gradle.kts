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
    systemProperty("minestom.inside-test", "true")
}
