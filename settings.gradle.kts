pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "console"

include(":app")
include(":framework:api")
include(":framework:core")
include(":framework:runtime")
include(":framework:runtime-apk")
include(":framework:runtime-shadow")
include(":framework:runtime-isolated")
include(":framework:privileged")
include(":framework:admin")
include(":module-sdk")
include(":module:deviceinfo")
include(":module:notifyshortcut")
include(":module:floatingwindow")
include(":module:timeterminal")

include(":module:pinnedshortcut")
include(":module:applauncher")