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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }   // libsu (OnePlus Guard)
    }
}
// Khôi phục binary thiếu (keystore/icon/companion zip) từ tools/binary/*.b64
// khi clone từ GitHub; file đã có thì giữ nguyên. Xem tools/restore-binaries.py.
run {
    val binaryDir = file("tools/binary")
    if (binaryDir.isDirectory) {
        binaryDir.listFiles { f -> f.name.endsWith(".b64") }?.forEach { b64 ->
            val dest = file(b64.name.removeSuffix(".b64").replace("__", "/"))
            if (!dest.exists() || dest.length() == 0L) {
                dest.parentFile.mkdirs()
                dest.writeBytes(java.util.Base64.getMimeDecoder().decode(b64.readText()))
            }
        }
    }
}
rootProject.name = "OnePlusAce3V"
include(":app", ":videoengine")
