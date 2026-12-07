import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

fun ProviderFactory.git(vararg args: String): Provider<String> =
    exec {
        commandLine("git", *args)
        isIgnoreExitValue = true
    }.standardOutput.asText.map(String::trim)

fun ProviderFactory.gitDirty(): Provider<Boolean> =
    git("status", "--porcelain").map(String::isNotEmpty)
