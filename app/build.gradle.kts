plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.abdo.dawak"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.abdo.dawak.v2"   // beside 1.11, not over it: he compares the two
        minSdk = 24
        targetSdk = 36
        versionCode = 50
        versionName = "2.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    val store = System.getenv("DAWAK_STORE_FILE")
    val hasStore = store != null && store.trim().isNotEmpty()

    signingConfigs {
        create("release") {
            if (hasStore) {
                storeFile = file(store!!)
                storePassword = System.getenv("DAWAK_STORE_PASSWORD")
                keyAlias = System.getenv("DAWAK_KEY_ALIAS")
                keyPassword = System.getenv("DAWAK_KEY_PASSWORD")
            }
        }
    }

    // a release task without the signing store must fail loudly: assembleRelease used to succeed
    // and produce an unsigned file that Play rejects and no phone installs
    afterEvaluate {
        gradle.taskGraph.whenReady {
            val releaseTask = allTasks.any {
                (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.endsWith("Release")
            }
            if (releaseTask && !hasStore) {
                throw GradleException("DAWAK_STORE_FILE is not set: a release build would be unsigned")
            }
        }
    }

    buildTypes {
        release {
            if (hasStore) signingConfig = signingConfigs.getByName("release")
            // R8 does not fit in this build box (2 GB): the daemon is killed during minification.
            // The release ships unshrunk; turning it on is one flag when a bigger box is available.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            // this box has 2 GB of RAM: an unbounded test JVM gets killed (exit 137)
            all { it.maxHeapSize = "720m" }
        }
    }

    // Room writes its schema here so a migration can be reviewed and tested
    ksp { arg("room.schemaLocation", "$projectDir/schemas") }

    lint {
        // lint is on and is run as its own task (see the note in docs/UPDATE.md). It is not
        // attached to assembleRelease here because lintVital needs more memory than this build
        // box has: the Gradle daemon is killed mid-analysis, which would fail every release.
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("androidx.room:room-testing:2.6.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
