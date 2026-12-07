plugins {
    id("lumen.java-conventions")
    `java-library`
    `maven-publish`
}

java {
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])

            pom {
                name = project.name
                url = "https://github.com/DustyDunesMC/Lumen"
                licenses {
                    license {
                        name = "GNU Affero General Public License v3.0 or later, with additional terms under section 7"
                        url = "https://github.com/DustyDunesMC/Lumen/blob/main/NOTICE.md"
                    }
                }
            }
        }
    }

    repositories {
        maven("https://maven.pkg.github.com/DustyDunesMC/Lumen") {
            name = "GitHubPackages"
            credentials {
                username = providers.environmentVariable("GITHUB_ACTOR").orElse(providers.gradleProperty("gpr.user")).orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orElse(providers.gradleProperty("gpr.key")).orNull
            }
        }
    }
}
