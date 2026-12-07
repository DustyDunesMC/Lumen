plugins {
    id("lumen.library-conventions")
}

dependencies {
    implementation(libs.jsoup)
    implementation(libs.jsvg)

    testImplementation(libs.gson)
}

tasks.test {
    maxHeapSize = "2g"
    workingDir = rootProject.projectDir
}

val samples = rootProject.file("examples/samples")
val classic = rootProject.file("examples/classic")
val scrollPages = file("src/test/resources/scroll")

fun prop(name: String): String? = providers.gradleProperty(name).orNull

fun JavaExec.bench(main: String, heap: String) {
    group = "lumen"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = main
    workingDir = rootProject.projectDir
    systemProperty("java.awt.headless", "true")
    maxHeapSize = heap
}

fun JavaExec.passThrough(vararg names: String) {
    names.forEach { name -> prop(name)?.let { systemProperty(name, it) } }
}

fun pageFiles(spec: String): List<String> = spec.split(',').filter { it.isNotBlank() }.map { rootProject.file(it).absolutePath }

tasks.register<JavaExec>("renderSamples") {
    bench("net.dustydunes.lumen.html.RenderSamples", "2g")
    val dir = prop("dir")?.let { rootProject.file(it) } ?: samples
    val out = layout.buildDirectory.dir("samples").get().asFile
    args = listOf(dir.absolutePath, out.absolutePath) + listOfNotNull(prop("only"))
    systemProperty("hover", prop("hover") ?: "")
}

tasks.register<JavaExec>("renderBench") {
    bench("net.dustydunes.lumen.html.RenderBench", "2g")
    val scroll = prop("scroll") ?: "0"
    val dirs = listOf(samples, classic) + if (scroll != "0") listOf(scrollPages) else listOf()
    args = dirs.map { it.absolutePath }
    systemProperty("runs", prop("runs") ?: "20")
    systemProperty("only", prop("only") ?: "")
    systemProperty("scroll", scroll)
    systemProperty("notches", prop("notches") ?: "12")
    systemProperty("views", prop("views") ?: "4")
}

tasks.register<JavaExec>("styleBench") {
    bench("net.dustydunes.lumen.html.StyleBench", "2g")
    args = listOf((prop("dir")?.let { rootProject.file(it) } ?: samples).absolutePath)
    passThrough("runs", "only", "out", "dump", "png")
}

tasks.register<JavaExec>("torture") {
    bench("net.dustydunes.lumen.html.Torture", "1g")
    args = (prop("src") ?: "cases").split(',')
    passThrough("timeout", "heap", "only", "out")
}

tasks.register<JavaExec>("loadBench") {
    bench("net.dustydunes.lumen.html.LoadBench", "3g")
    systemProperty("samples", samples.absolutePath)
    systemProperty("shipped", classic.absolutePath)
    passThrough(
        "pages", "sessions", "render", "modes", "bands", "secs", "warm", "send", "out", "tag",
        "nowarmcell", "adaptive", "ahead", "reps", "verify", "aheadevery",
    )
    prop("jvm")?.let { jvmArgs(it.split(' ')) }
}

tasks.register<JavaExec>("allocBench") {
    bench("net.dustydunes.lumen.html.AllocBench", "2g")
    val defaults = "examples/classic/menu.html,examples/samples/landing.html,examples/classic/shop.html,core/src/test/resources/scroll/long.html"
    args = pageFiles(prop("pages") ?: defaults)
    passThrough("runs", "ops")
    prop("jvm")?.let { jvmArgs(it.split(' ')) }
}

tasks.register<JavaExec>("hoverCost") {
    bench("net.dustydunes.lumen.html.HoverCost", "2g")
    args = (prop("pages") ?: "").split(',').filter { it.isNotBlank() }
    systemProperty("samples", samples.absolutePath)
    systemProperty("shipped", classic.absolutePath)
    systemProperty("runs", prop("runs") ?: "5")
}

tasks.register<JavaExec>("renderDiff") {
    bench("net.dustydunes.lumen.html.RenderDiff", "2g")
    val names = listOf("before", "after", "out")
    val missing = names.filter { prop(it) == null }
    if (missing.isEmpty()) args = names.map { rootProject.file(prop(it)!!).absolutePath } + listOfNotNull(prop("title"))
    doFirst {
        if (missing.isNotEmpty()) throw GradleException("renderDiff needs " + missing.joinToString(" ") { "-P$it=<dir>" })
    }
}

tasks.register("benchClasspath") {
    group = "lumen"
    val classpath = sourceSets.test.get().runtimeClasspath
    dependsOn("testClasses")
    doLast { println(classpath.asPath) }
}
