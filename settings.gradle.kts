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
dependencyResolutionManagement {
    // 注意：/Users/mac/.gradle/init.d/mirror.gradle 会注入 maven 镜像仓库，
    // 不能用 FAIL_ON_PROJECT_REPOS，否则初始化脚本注入的仓库使构建失败。
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "QR-helper-Android"
include(":app")
