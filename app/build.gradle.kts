plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Устройство базы каждой версии: по этим файлам проверяются переносы данных
room3 {
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "app.chaiapp"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.chaiapp"
        minSdk = 31
        targetSdk = 37
        versionCode = 3
        versionName = "0.3"
    }

    // Один ключ подписи для всех сборок: новая сборка встаёт поверх старой. В git не попадает.
    val testKey = rootProject.file("signing/debug.keystore")
    if (testKey.exists()) signingConfigs.getByName("debug") { storeFile = testKey }

    buildTypes {
        // Пробная сборка живёт рядом с настоящей и своего дневника ей не отдаёт
        debug {
            applicationIdSuffix = ".stand"
            versionNameSuffix = "-stand"
            resValue("string", "app_label", "ChaiApp Стенд")
        }
        release {
            resValue("string", "app_label", "ChaiApp")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        localeFilters += listOf("en", "ru")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        textReport = true
        textOutput = file("build/reports/lint.txt")
    }
}

// Снимки экранов пишутся при каждом прогоне тестов в app/build/screenshots
tasks.withType<Test>().configureEach {
    systemProperty("roborazzi.test.record", "true")
    // Быстрый просмотр: -Pquick снимает каждый экран один раз, на обычном телефоне
    systemProperty("shots.quick", providers.gradleProperty("quick").isPresent.toString())
    // Вид меняли нарочно: -Precord переписывает образцы в src/test/screens
    systemProperty("shots.record", providers.gradleProperty("record").isPresent.toString())
    // Снимки держат много памяти: каждому набору тестов свой процесс
    setForkEvery(1)
    maxHeapSize = "1g"
    // Без этого Robolectric не запускается на свежей Java
    jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.framework)
    ksp(libs.room.compiler)

    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
