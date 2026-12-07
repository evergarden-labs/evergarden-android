package com.ysj.evergarden.network.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import com.ysj.evergarden.network.ApiJson

/** 서버가 주는 토큰 한 쌍 (로그인 · 복구 · 재발급 응답의 `data`) */
@Serializable
data class TokenPair(val accessToken: String, val refreshToken: String)

interface TokenStore {
  fun load(): TokenPair?
  fun save(tokens: TokenPair)
  fun clear()
}

/** 테스트용 · 메모리에만 두는 저장소 */
class InMemoryTokenStore(private var tokens: TokenPair? = null) : TokenStore {
  override fun load() = tokens
  override fun save(tokens: TokenPair) { this.tokens = tokens }
  override fun clear() { tokens = null }
}

/**
 * 토큰을 기기에 암호화해서 저장해요 (iOS는 Keychain).
 * 암호 키는 Android Keystore 안에서만 쓰이고 앱 밖으로 꺼낼 수 없어요. 저장된 글자는 AES-GCM으로 잠근 값이에요.
 * 앱을 지우거나 키가 사라지면(기기 초기화 등) 읽지 못하는데, 그땐 로그아웃 상태로 보고 다시 로그인하면 돼요.
 */
class KeystoreTokenStore(context: Context) : TokenStore {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  override fun load(): TokenPair? {
    val saved = prefs.getString(KEY_TOKENS, null) ?: return null
    return runCatching {
      val bytes = Base64.decode(saved, Base64.NO_WRAP)
      val iv = bytes.copyOfRange(0, IV_SIZE)
      val cipher = Cipher.getInstance(TRANSFORMATION).apply {
        init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
      }
      val json = cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
      ApiJson.decodeFromString(TokenPair.serializer(), json)
    }.getOrElse {
      // 키가 바뀌었거나 값이 깨짐 → 쓸 수 없는 값이니 지우고 로그아웃 상태로
      clear()
      null
    }
  }

  override fun save(tokens: TokenPair) {
    val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
    val sealed = cipher.iv + cipher.doFinal(ApiJson.encodeToString(TokenPair.serializer(), tokens).encodeToByteArray())
    prefs.edit().putString(KEY_TOKENS, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
  }

  override fun clear() {
    prefs.edit().remove(KEY_TOKENS).apply()
  }

  private fun key(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
      init(
        KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .build(),
      )
    }.generateKey()
  }

  private companion object {
    const val PREFS = "eg_auth"
    const val KEY_TOKENS = "tokens"
    const val KEY_ALIAS = "eg_auth_tokens"
    const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_SIZE = 12
    const val TAG_BITS = 128
  }
}
