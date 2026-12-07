plugins {
    id("lumen.library-conventions")
}

dependencies {
    api(project(":lumen-core"))
    implementation(libs.rhino)
}
