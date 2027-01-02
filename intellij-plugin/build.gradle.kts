plugins {
    kotlin("jvm")
    id("org.jetbrains.intellij.platform") version "2.10.5"
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    intellijPlatform {
        intellijIdeaCommunity("2025.2.4")
    }
}

intellijPlatform {
    projectName = "QueryDelta"
    buildSearchableOptions = false
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "252.27397.103"
            untilBuild = "252.27397.103"
        }
    }
}
