// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
rootProject.name = "gostcord-manager"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

include(":app")
