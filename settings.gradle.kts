pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "RenovateIt"
include(":app", ":core:math", ":core:database", ":core:settings")
include(":core:geometry")
include(":feature:tiles")
include(":feature:flooring")
include(":feature:wallpaper")
include(":feature:painting")
include(":feature:shopping")
include(":core:backup")
include(":core:ads")
