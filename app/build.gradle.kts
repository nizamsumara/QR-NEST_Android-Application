plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.nizamsumara.qrnest"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.nizamsumara.qrnest"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        javaCompileOptions.annotationProcessorOptions.arguments["room.schemaLocation"] =
            layout.projectDirectory.dir("schemas").asFile.absolutePath
    }


    buildTypes {
        release {
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.material)
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
}
