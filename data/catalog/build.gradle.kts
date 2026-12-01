plugins {
    alias(libs.plugins.rustor.android.library)
    alias(libs.plugins.rustor.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

val catalogBaseUrl = providers.gradleProperty("RUSTOR_CATALOG_BASE_URL")
    .orElse("http://10.0.2.2:8080/")

android {
    namespace = "com.rustor.data.catalog"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        buildConfigField(
            "String",
            "CATALOG_BASE_URL",
            "\"${catalogBaseUrl.get()}\"",
        )
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)

    testImplementation(libs.bundles.testing.unit)
    testImplementation(libs.bundles.testing.robolectric)
    testImplementation(libs.androidx.room.runtime)
}