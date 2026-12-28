plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.dynamic.feature) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

val latestTag: String? = runCatching {
    providers.exec {
        commandLine("git", "describe", "--tags", "--match", "v*", "--abbrev=0")
    }.standardOutput.asText.get().trim().removePrefix("v").takeIf { it.isNotBlank() }
}.getOrNull()

val resolvedVersionName = latestTag ?: "1.0.23"
val resolvedPatch = resolvedVersionName.split(".").lastOrNull()?.toIntOrNull() ?: 23
val resolvedVersionCode = 904 + (resolvedPatch - 18).coerceAtLeast(0)

extra["resConfig"] = listOf("en")
extra["versionCode"] = resolvedVersionCode
extra["versionName"] = resolvedVersionName
extra["compileSdkVersion"] = 37
extra["minSdkVersion"] = 35
extra["targetSdkVersion"] = 35

allprojects {
    configurations.all {
        exclude(group = "com.google.code.findbugs", module = "jsr305")
    }
}

