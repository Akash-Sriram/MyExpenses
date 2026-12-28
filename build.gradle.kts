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

val versionInfoFallback: Pair<Int, String> = runCatching {
    val xml = file("myExpenses/src/main/res/values/version_info.xml").readText()
    val match = Regex("""<item>(\d+);([^;]+);""").find(xml)
    if (match != null) {
        match.groupValues[1].toInt() to match.groupValues[2].trim()
    } else 908 to "1.0.22"
}.getOrDefault(908 to "1.0.22")

val resolvedVersionName = latestTag ?: versionInfoFallback.second
val resolvedPatch = resolvedVersionName.split(".").lastOrNull()?.toIntOrNull()
val resolvedVersionCode = if (latestTag != null && resolvedPatch != null) {
    904 + (resolvedPatch - 18).coerceAtLeast(0)
} else {
    versionInfoFallback.first
}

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

