package com.example.smartresidentialcomplex.data.auth

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.delay
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.http.Body
import retrofit2.http.POST

enum class UserRole(val titleUa: String) {
    ADMIN("Адміністратор ЖК"),
    RESIDENT("Мешканець квартири"),
    GUEST("Неавторизований")
}

data class LoginRequestDto(
    val email: String,
    val password: String
)

data class AuthResponseDto(
    val accessToken: String,
    val tokenType: String = "Bearer"
)

interface MockAuthApiService {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): AuthResponseDto
}

/**
 * Архітектурне рішення (Завдання 11 — Mocked Auth API + JWT):
 * Ендпоінт автентифікації для двох ролей системи:
 * - admin@kwota.ua (пароль: admin123) -> роль ADMIN
 * - yana@kwota.ua (пароль: user123) або будь-який інший валідний email -> роль RESIDENT
 */
class FakeAuthApiServiceImpl : MockAuthApiService {

    private data class MockUserAccount(
        val email: String,
        val password: String,
        val role: UserRole,
        val fullName: String
    )

    private val testAccounts = listOf(
        MockUserAccount("admin@kwota.ua", "admin123", UserRole.ADMIN, "Головний інженер ЖК"),
        MockUserAccount("yana@kwota.ua", "user123", UserRole.RESIDENT, "Яна Марусіна (кв. 22)")
    )

    override suspend fun login(request: LoginRequestDto): AuthResponseDto {
        delay(450)
        val normalizedEmail = request.email.trim().lowercase()

        val matched = testAccounts.find { it.email == normalizedEmail }
            ?: if (normalizedEmail.isNotBlank() && request.password.length >= 4) {
                MockUserAccount(normalizedEmail, request.password, UserRole.RESIDENT, "Мешканець ЖК")
            } else {
                null
            }

        if (matched == null || (testAccounts.any { it.email == normalizedEmail } && matched.password != request.password)) {
            val errorJson = """{"error":"Invalid credentials","message":"Невірний email або пароль"}"""
            val body = errorJson.toResponseBody("application/json".toMediaTypeOrNull())
            throw HttpException(retrofit2.Response.error<Any>(401, body))
        }

        val jwt = createJwtToken(
            email = matched.email,
            role = matched.role,
            fullName = matched.fullName
        )
        return AuthResponseDto(accessToken = jwt)
    }

    companion object {
        fun createJwtToken(
            email: String,
            role: UserRole,
            fullName: String,
            expiresInSeconds: Long = 3600L
        ): String {
            val headerJson = JSONObject().apply {
                put("alg", "HS256")
                put("typ", "JWT")
            }.toString()

            val payloadJson = JSONObject().apply {
                put("sub", email)
                put("name", fullName)
                put("role", role.name)
                put("exp", (System.currentTimeMillis() / 1000L) + expiresInSeconds)
            }.toString()

            val headerB64 = Base64.encodeToString(headerJson.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val payloadB64 = Base64.encodeToString(payloadJson.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val fakeSignature = Base64.encodeToString("kwota_secret_sig".toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

            return "$headerB64.$payloadB64.$fakeSignature"
        }
    }
}

object AuthSessionManager {
    private const val PREFS_NAME = "kwota_auth_prefs"
    private const val KEY_JWT_TOKEN = "jwt_token"
    private const val KEY_REMEMBER_ME = "remember_me"

    private var inMemoryToken: String? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_REMEMBER_ME, false)) {
            inMemoryToken = prefs.getString(KEY_JWT_TOKEN, null)
        }
    }

    fun saveToken(token: String, rememberMe: Boolean) {
        inMemoryToken = token
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putBoolean(KEY_REMEMBER_ME, rememberMe)
            if (rememberMe) putString(KEY_JWT_TOKEN, token) else remove(KEY_JWT_TOKEN)
            apply()
        }
    }

    fun getToken(): String? = inMemoryToken

    fun corruptTokenForTest() {
        inMemoryToken = "invalid.corrupted.jwt_token"
    }

    fun clearSession() {
        inMemoryToken = null
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    fun getDecodedRole(): UserRole {
        val payload = decodePayload() ?: return UserRole.GUEST
        val roleName = payload.optString("role", UserRole.GUEST.name)
        return runCatching { UserRole.valueOf(roleName) }.getOrDefault(UserRole.GUEST)
    }

    fun getUserDisplayName(): String {
        val payload = decodePayload() ?: return "Гість"
        return payload.optString("name", payload.optString("sub", "Користувач"))
    }

    fun isTokenValid(): Boolean {
        val payload = decodePayload() ?: return false
        val exp = payload.optLong("exp", 0L)
        return exp > (System.currentTimeMillis() / 1000L)
    }

    private fun decodePayload(): JSONObject? {
        val token = inMemoryToken ?: return null
        val parts = token.split(".")
        if (parts.size != 3) return null
        return runCatching {
            val decodedBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP)
            JSONObject(String(decodedBytes))
        }.getOrNull()
    }
}

class AuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val token = AuthSessionManager.getToken()

        if (token.isNullOrBlank() || !AuthSessionManager.isTokenValid()) {
            val unauthorizedBody = """{"status":401,"error":"Unauthorized","message":"Доступ заборонено: відсутній або невалідний JWT-токен"}"""
                .toResponseBody("application/json".toMediaTypeOrNull())
            return Response.Builder()
                .request(originalRequest)
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .body(unauthorizedBody)
                .build()
        }

        val authorizedRequest = originalRequest.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()

        return chain.proceed(authorizedRequest)
    }
}