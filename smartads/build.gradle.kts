plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "com.smartads.sdk"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 24

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.keep")

        externalNativeBuild {
            cmake {
                cppFlags("")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

group = "com.github.Jaimin1710"
version = "1.0.16"

afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                from(components["release"])
                groupId = "com.github.Jaimin1710"
                artifactId = "smartads"
                version = "1.0.16"
            }
        }
    }
}

dependencies {
    api(libs.appcompat)
    api(libs.material)
    api(libs.cardview)
    api(libs.constraintlayout)
    api(libs.browser)

    // Google Mobile Ads & AdMob Meta Mediation
    api(libs.play.services.ads)
    api(libs.admob.facebook.mediation)

    // TradPlus SDK, TradPlus Facebook Adapter, Audience Network & Facebook Core
    api(libs.tradplus)
    api(libs.tradplus.facebook)
    api(libs.audience.network)
    api(libs.facebook.core)

    // UI & Utility SDKs
    api(libs.shimmer)
    api(libs.glide)
    api(libs.lifecycle.process)
    api(libs.work.runtime)
    api(libs.installreferrer)

    // Firebase Analytics & Crashlytics (host apps supply google-services.json)
    api(platform(libs.firebase.bom))
    api(libs.firebase.analytics)
    api(libs.firebase.crashlytics)

    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.ow2.asm:asm:9.11.1")
    testImplementation("org.ow2.asm:asm-commons:9.11.1")
    testImplementation("org.ow2.asm:asm-tree:9.11.1")
    testImplementation("androidx.test:core:1.6.1")
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}