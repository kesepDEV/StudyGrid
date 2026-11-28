package app.studygrid

import kotlinx.coroutines.sync.withLock

import android.app.Activity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.credentials.*
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

private class AccountRequestFailure(val status: Int): Exception()

internal class GoogleSession(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("studygrid-google-auth", 0)
    private val client = OkHttpClient()
    private val key = BuildConfig.GOOGLE_SUPABASE_KEY
    val configured = key.startsWith("sb_publishable_") && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()
    var user by mutableStateOf<JSONObject?>(null)
        private set

    private suspend fun post(path: String, body: JSONObject, token: String? = null) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/auth/v1/$path")
            .header("apikey", key).post(body.toString().toRequestBody("application/json".toMediaType()))
        if (token != null) request.header("Authorization", "Bearer $token")
        client.newCall(request.build()).execute().use {
            if (!it.isSuccessful) throw AccountRequestFailure(it.code)
            JSONObject(it.body?.string()?.ifBlank { "{}" } ?: "{}")
        }
    }

    private fun save(session: JSONObject) {
        val account = session.getJSONObject("user")
        check(account.getString("id").isNotBlank())
        prefs.edit().putString("session", session.toString()).apply()
        user = account
    }

    fun saved()=prefs.getString("session",null)?.let(::JSONObject)
    // Process-wide: the app and the LIVE notification buttons may refresh at once, and refresh tokens rotate.
    companion object{private val refreshing=kotlinx.coroutines.sync.Mutex()}
    /** A usable access token, refreshing an expired session once even when several callers ask at the same time. */
    suspend fun fresh():String?=Companion.refreshing.withLock{
        val s=saved()?:return@withLock null
        if(s.optLong("expires_at")>System.currentTimeMillis()/1000+60)return@withLock s.optString("access_token")
        runCatching{restore()}
        saved()?.takeIf{it.optLong("expires_at")>System.currentTimeMillis()/1000+60}?.optString("access_token")
    }
    suspend fun restore() {
        val existing = prefs.getString("session", null)?.let(::JSONObject) ?: return
        user = existing.getJSONObject("user")
        try {
            save(post("token?grant_type=refresh_token", JSONObject().put("refresh_token", existing.getString("refresh_token"))))
        } catch (failure: AccountRequestFailure) {
            if (failure.status in listOf(400,401,403)) clear()
            throw failure
        }
    }

    suspend fun signIn(activity: Activity) {
        val nonce = UUID.randomUUID().toString()
        val hashed = MessageDigest.getInstance("SHA-256").digest(nonce.toByteArray()).joinToString("") { "%02x".format(it) }
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).setNonce(hashed).build()
        val credential = CredentialManager.create(activity)
            .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        check(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        save(post("token?grant_type=id_token", JSONObject().put("provider", "google").put("id_token", token).put("nonce", nonce)))
    }

    private fun clear() {
        prefs.edit().remove("session").apply()
        user = null
    }

    suspend fun signOut(activity: Activity) {
        val existing = prefs.getString("session", null)?.let(::JSONObject)
        clear()
        try {
            if (existing != null) post("logout?scope=local", JSONObject(), existing.optString("access_token"))
        } finally {
            CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
        }
    }
}

@Composable internal fun GoogleAccount(activity: Activity, session:GoogleSession) {

    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val account = session.user
    Text("Google 계정으로 기기 간 학습 기록을 동기화해요.")
    account?.let {
        val email = it.optString("email")
        Text(it.optJSONObject("user_metadata")?.optString("full_name").orEmpty().ifBlank { email })
        Text(email)
    }
    Button(enabled = session.configured && !busy, onClick = {
        busy = true
        message = ""
        scope.launch {
            try { if (account == null) session.signIn(activity) else session.signOut(activity) }
            catch (_: GetCredentialCancellationException) { message = "Google 로그인이 취소됐어요." }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = "계정 요청에 실패했어요. 다시 시도해 주세요." }
            finally { busy = false }
        }
    }) { Text(if (busy) "계정 확인 중…" else if (account == null) "Google로 로그인" else "로그아웃") }
    if (!session.configured) Text("이 빌드에는 Google 로그인 설정이 필요해요.")
    if (message.isNotBlank()) Text(message)
}
