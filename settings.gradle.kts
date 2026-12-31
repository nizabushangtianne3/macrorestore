// 插件与依赖仓库只在 settings 里声明，子项目不得自带仓库（FAIL_ON_PROJECT_REPOS）。
// 国内本机直连 Maven Central 只有零点几 MB/s 且经常挂起：本机构建把阿里云镜像放在最前（实测 4 MB/s 以上），
// 官方源在后兜底（Gradle 只在前一个仓库 404 时才换下一个）；CI 在海外，走官方源 + GCS 镜像。
pluginManagement {
    val gcs = "https://maven-central.storage-download.googleapis.com/maven2/"
    val ci = System.getenv("CI") == "true"
    repositories {
        if (!ci) {
            maven("https://maven.aliyun.com/repository/gradle-plugin")
            maven("https://maven.aliyun.com/repository/google")
            maven("https://maven.aliyun.com/repository/public")
        }
        google()
        if (ci) maven(gcs)
        mavenCentral()
        if (!ci) maven(gcs)
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    val gcs = "https://maven-central.storage-download.googleapis.com/maven2/"
    val ci = System.getenv("CI") == "true"
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (!ci) {
            maven("https://maven.aliyun.com/repository/google")
            maven("https://maven.aliyun.com/repository/public")
        }
        google()
        if (ci) maven(gcs)
        mavenCentral()
        if (!ci) maven(gcs)
    }
}

rootProject.name = "MacroRestore"
include(":app")
