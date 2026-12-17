pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // KYC SDK repository. The URL is in kyc.properties (not in git),
        // credentials come from ~/.gradle/gradle.properties.
        val kycProperties = java.util.Properties().apply {
            val file = rootDir.resolve("kyc.properties")
            if (file.exists()) file.inputStream().use { load(it) }
        }
        kycProperties.getProperty("nexusUrl")?.let { repositoryUrl ->
            maven {
                url = uri(repositoryUrl)
                credentials {
                    username = providers.gradleProperty("nexusUsername").orNull
                    password = providers.gradleProperty("nexusPassword").orNull
                }
                content { includeGroup("tr.com.havelsan") }
            }
        }
    }
}

rootProject.name = "KYC Connect Android"
include(":app")
 