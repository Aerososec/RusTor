package com.rustor.core.model

data class DevicePackageState(
    val installation: PackageInstallation = PackageInstallation.ABSENT,
    val pending: PackageAction? = null,
    val problem: PackageProblem? = null,
)

enum class PackageInstallation {
    ABSENT,
    INSTALLED_BY_RUSTOR,
    INSTALLED_ELSEWHERE,
}

enum class PackageAction {
    INSTALL,
    UNINSTALL,
}

enum class PackageProblem {
    SOURCE_ACCESS,
    APK_UNAVAILABLE,
    INTERRUPTED,
    BLOCKED,
    INCOMPATIBLE,
    CONFLICT,
    STORAGE,
    UNKNOWN,
}
