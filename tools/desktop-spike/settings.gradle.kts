// Throw-away check for the desktop version (plan step 1). Not part of the app build.
pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "desktop-spike"
