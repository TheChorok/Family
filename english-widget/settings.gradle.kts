// 안드로이드 앱 빌드 (GitHub Actions에서 실행). 순수 로직은 core(별도 빌드)를 포함해서 사용.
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
rootProject.name = "english-widget"
includeBuild("core")
include(":app")
