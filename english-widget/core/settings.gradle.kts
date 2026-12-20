// core: 안드로이드 의존성이 없는 순수 Kotlin 로직. 이 폴더만으로도 빌드·테스트 가능 (./gradlew -p core test)
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories { mavenCentral() }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}
rootProject.name = "core"
