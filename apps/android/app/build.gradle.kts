import java.util.Properties
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose"); id("com.google.gms.google-services") }
val local = Properties().apply { val f=rootProject.file("local.properties");if(f.exists())f.inputStream().use { load(it) } }
android {
 namespace="app.studygrid"
 sourceSets["main"].assets.srcDir("../../../shared")
 compileSdk=36
 defaultConfig {
  listOf("GOOGLE_WEB_CLIENT_ID" to "google.webClientId", "GOOGLE_SUPABASE_KEY" to "supabase.publishableKey").forEach { (name, property) ->
   val value=local.getProperty(property, "")
   val pattern=if(name=="GOOGLE_SUPABASE_KEY") Regex("sb_publishable_[A-Za-z0-9_-]+") else Regex("[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com")
   require(value.isEmpty() || pattern.matches(value)) { "Invalid public setting: $property" }
   buildConfigField("String",name,"\"$value\"")
  }
  testInstrumentationRunner="app.studygrid.ReliabilityProbe"
  applicationId="app.studygrid";minSdk=26;targetSdk=35;versionCode=35;versionName="3.11.0"
  buildConfigField("String","SPOTIFY_CLIENT_ID","\"${local.getProperty("spotify.clientId","").ifBlank { "a0692352b3fa41a9beca1814d42f6aee" }}\"")
  buildConfigField("String","SUPABASE_URL","\"${local.getProperty("supabase.url","")}\"")
  buildConfigField("String","SUPABASE_KEY","\"${local.getProperty("supabase.key","")}\"")
 }
 // Release builds (what CI ships) are shrunk with R8: unused library code and resources drop out
 // and the rest is optimized, so the APK is smaller and starts faster. App classes keep their names
 // (see proguard-rules.pro); debug builds and unit tests are unchanged.
 buildTypes { release { isMinifyEnabled=true;isShrinkResources=true;proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"),"proguard-rules.pro") } }
 buildFeatures { compose=true;buildConfig=true }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget="17" }
 testOptions { unitTests { isIncludeAndroidResources=true; all { it.systemProperty("uiShots",(project.findProperty("uiShots")?:"false").toString()) } } }
}
dependencies {
 implementation("androidx.credentials:credentials:1.3.0")
 implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
 implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
 implementation(files("libs/spotify-app-remote-release-0.8.0.aar"))
 implementation("com.google.code.gson:gson:2.11.0")
 implementation("com.google.android.gms:play-services-auth:21.3.0")
 implementation(platform("androidx.compose:compose-bom:2025.04.01"))
 implementation("androidx.activity:activity-compose:1.10.1")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.foundation:foundation")
 implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
 implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
 implementation("com.squareup.okhttp3:okhttp:4.12.0")
 implementation("dev.chrisbanes.haze:haze:1.6.4")
 implementation("com.google.zxing:core:3.5.3")
 implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
 implementation("com.google.firebase:firebase-messaging")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
 implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
 implementation("androidx.work:work-runtime-ktx:2.10.0")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.robolectric:robolectric:4.14.1")
 testImplementation(platform("androidx.compose:compose-bom:2025.04.01"))
 testImplementation("androidx.compose.ui:ui-test-junit4")
 debugImplementation("androidx.compose.ui:ui-test-manifest")
}
