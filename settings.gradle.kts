pluginManagement {
    repositories {
        // 国内镜像优先（google/mavenCentral 的阿里云镜像），官方源作兜底
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("com.android.application") version "8.5.2" apply false
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        // Xposed 官方遗留 API 仓库（api-82）
        maven("https://api.xposed.info/")
    }
}

rootProject.name = "YikeAdBlocker"
include(":app")
