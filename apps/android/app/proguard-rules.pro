# StudyGrid R8 rules. Libraries (Firebase, Play services, OkHttp, Gson, WorkManager, coroutines,
# Compose) ship their own consumer rules; these cover the rest conservatively.

# Keep all app classes and members as written: JSON, WebView bridges, services, receivers and
# workers are wired by name, so only library code is shrunk and obfuscated.
-keep class app.studygrid.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Spotify App Remote (local AAR without consumer rules): its protocol types go through Gson.
-keep class com.spotify.** { *; }
-dontwarn com.spotify.**

# Credential Manager loads the Play services provider by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
