plugins {
    alias(budgetplus.plugins.kotlin.multiplatform)
    alias(budgetplus.plugins.metro)
    alias(budgetplus.plugins.compose.multiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.resources)
            api(libs.navigation3.runtime)
            implementation(libs.coil)
            implementation(libs.kermit)
            implementation(libs.keval)
        }

        androidMain.dependencies {
            implementation(libs.android.activity)
        }
    }
    android.androidResources.enable = true
}

compose.resources {
    publicResClass = true
}
