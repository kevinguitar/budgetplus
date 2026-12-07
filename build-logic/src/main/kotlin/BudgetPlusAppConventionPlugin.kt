import com.android.build.api.dsl.ApplicationExtension
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import common.libs
import common.localProperty
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import kotlin.math.pow

class BudgetPlusAppConventionPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.apply(plugin = project.libs.plugins.android.application.get().pluginId)
        project.apply(plugin = project.libs.plugins.google.services.get().pluginId)
        project.apply(plugin = project.libs.plugins.firebase.crashlytics.get().pluginId)
        project.apply(plugin = project.libs.plugins.kotlin.serialization.get().pluginId)
        project.apply<KotlinAndroidConventionPlugin>()

        val appId = project.property("appId").toString()
        val appVersion = project.property("appVersion").toString()

        /**
         *  Major version * 10^6
         *  Minor version * 10^3
         *  Bugfix version * 10^0
         *
         *  "1.1.4"     to 1001004
         *  "3.100.1"   to 3100001
         *  "10.52.39"  to 10052039
         */
        val appVersionCode = appVersion
            .split(".")
            .reversed()
            .mapIndexed { index, num ->
                num.toInt() * 10.0.pow(index * VERSION_DIGIT).toInt()
            }
            .sum()

        project.extensions.configure<ApplicationExtension> {
            defaultConfig {
                applicationId = appId
                targetSdk = project.libs.versions.compileAndroidSdk.get().toInt()
                versionName = appVersion
                versionCode = appVersionCode

                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                vectorDrawables {
                    useSupportLibrary = true
                }

                androidResources {
                    @Suppress("UnstableApiUsage")
                    localeFilters.addAll(
                        listOf("en", "zh-rCN", "zh-rTW", "zh-rHK", "zh-rMO", "ja-rJP", "ko-rKR")
                    )
                }
            }

            signingConfigs {
                named("debug") {
                    storeFile = project.rootProject.file("misc/debug.keystore")
                }
                create("release") {
                    storeFile = project.localProperty("KEYSTORE_PATH")?.let { project.rootProject.file(it) }
                    storePassword = project.localProperty("KEYSTORE_PASSWORD")
                    keyAlias = project.localProperty("KEYSTORE_ALIAS")
                    keyPassword = project.localProperty("KEYSTORE_PASSWORD")
                }
            }

            buildTypes {
                getByName("debug") {
                    // Debug builds point at the staging Firebase project instead of production.
                    applicationIdSuffix = ".stage"
                    versionNameSuffix = "-stage"
                }
                create("uiTest") {
                    initWith(getByName("debug"))
                    matchingFallbacks += listOf("debug")
                    // Maestro launches/clears the app by a hardcoded id (appId: com.kevlina.budgetplus in
                    // ui-tests/*.yml, and `adb pm clear com.kevlina.budgetplus`), so the uiTest APK must keep the
                    // production applicationId; drop the staging suffix inherited from debug. Firebase is still routed
                    // to the local emulators via UiTestEnvironment, so the id only needs to match Maestro + the
                    // google-services package check, not a project.
                    applicationIdSuffix = null
                    versionNameSuffix = null
                }
                getByName("release") {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    signingConfig = signingConfigs.getByName("release")
                    proguardFiles(
                        getDefaultProguardFile("proguard-android-optimize.txt"),
                        "proguard-rules.pro"
                    )
                    configure<CrashlyticsExtension> {
                        mappingFileUploadEnabled = true
                        nativeSymbolUploadEnabled = true
                    }
                }
            }

            lint {
                warningsAsErrors = true
            }
        }
    }

    private companion object {
        const val VERSION_DIGIT = 3
    }
}
