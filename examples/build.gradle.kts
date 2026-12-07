plugins {
    id("lumen.java-conventions")
}

dependencies {
    implementation(project(":lumen-minestom"))
    implementation(project(":lumen-scripts"))
    implementation(libs.minestom)
    runtimeOnly(libs.logback)
}
