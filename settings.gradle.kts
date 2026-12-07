pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google {
      content {
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
      }
    }
    mavenCentral()
    // 카카오 SDK는 카카오 저장소에만 있어요
    maven("https://devrepo.kakao.com/nexus/content/groups/public/") {
      content { includeGroup("com.kakao.sdk") }
    }
    // 카카오맵 SDK (플래너 코스 지도)
    maven("https://devrepo.kakao.com/nexus/repository/kakaomap-releases/") {
      content { includeGroup("com.kakao.maps.open") }
    }
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "EverGarden"

include(":app")
