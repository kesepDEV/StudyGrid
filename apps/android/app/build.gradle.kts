import java.util.Properties
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
val local = Properties().apply { val f=rootProject.file("local.properties");if(f.exists())f.inputStream().use { load(it) } }
android {
 namespace="app.studygrid"
 compileSdk=35
 defaultConfig {
  applicationId="app.studygrid";minSdk=26;targetSdk=35;versionCode=1;versionName="0.1.0"
  buildConfigField("String","SUPABASE_URL","\"${local.getProperty("supabase.url","")}\"")
  buildConfigField("String","SUPABASE_KEY","\"${local.getProperty("supabase.key","")}\"")
 }
 buildFeatures { compose=true;buildConfig=true }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget="17" }
}
dependencies {
 implementation(platform("androidx.compose:compose-bom:2025.04.01"))
 implementation("androidx.activity:activity-compose:1.10.1")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.foundation:foundation")
 implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
 implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
 implementation("com.squareup.okhttp3:okhttp:4.12.0")
 testImplementation("junit:junit:4.13.2")
}
