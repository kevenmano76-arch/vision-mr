pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "vision-mr"

include(":app")

// Google Cardboard SDK (open source, modern). It is cloned by scripts/setup-cardboard-sdk.sh
// into third_party/cardboard. Nothing is committed to this repo for it.
val cardboardSdkDir = file("third_party/cardboard/sdk")
if (!cardboardSdkDir.resolve("build.gradle").exists()) {
    throw GradleException(
        "Cardboard SDK não encontrado em third_party/cardboard.\n" +
            "Rode primeiro:  bash scripts/setup-cardboard-sdk.sh\n" +
            "(No Windows, use o Git Bash.)"
    )
}
include(":cardboard-sdk")
project(":cardboard-sdk").projectDir = cardboardSdkDir
