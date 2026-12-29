plugins { id("salud360.kmp.compose") }

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
        }
    }
}

// Spec 010 (T10): el selector de imagen de Android usa `rememberLauncherForActivityResult` (la misma biblioteca que ya usa
// `features/hc`; no es una dependencia nueva del proyecto).
kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
    }
}
