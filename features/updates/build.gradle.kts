plugins { id("com.android.library") }
android { namespace = "dev.mokomis.oppopilot.updates"; compileSdk = 36
 defaultConfig { minSdk = 31 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":core")) }
