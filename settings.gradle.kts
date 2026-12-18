pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "puriyum"

include(":app")
include(":core:model")
include(":core:dsp")
include(":core:recognition")
include(":core:ml")
include(":core:audio")
include(":core:speech")
include(":core:data")
include(":core:designsystem")
include(":core:ui")
include(":feature:onboarding")
include(":feature:speak")
include(":feature:care")
include(":tools:eval")
include(":tools:detekt-rules")
