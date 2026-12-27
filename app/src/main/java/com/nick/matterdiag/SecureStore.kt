package com.nick.matterdiag

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureStore(
    context: Context
) {

    private val prefs =
        context.getSharedPreferences(
            "matter_diag_secure",
            Context.MODE_PRIVATE
        )

    private val keyAlias =
        "matter_diag_secure_key"

    private val keyStore =
        KeyStore.getInstance(
            "AndroidKeyStore"
        ).apply {
            load(null)
        }

    private fun getOrCreateKey(): SecretKey {

        val existing =
            keyStore.getKey(
                keyAlias,
                null
            ) as? SecretKey

        if (existing != null) {
            return existing
        }

        val generator =
            KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )

        val spec =
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(
                    KeyProperties.BLOCK_MODE_GCM
                )
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setKeySize(256)
                .build()

        generator.init(spec)

        return generator.generateKey()
    }

    fun putString(
        name: String,
        value: String
    ) {

        val cipher =
            Cipher.getInstance(
                "AES/GCM/NoPadding"
            )

        cipher.init(
            Cipher.ENCRYPT_MODE,
            getOrCreateKey()
        )

        val encrypted =
            cipher.doFinal(
                value.toByteArray(
                    Charsets.UTF_8
                )
            )

        val iv =
            Base64.encodeToString(
                cipher.iv,
                Base64.NO_WRAP
            )

        val ciphertext =
            Base64.encodeToString(
                encrypted,
                Base64.NO_WRAP
            )

        prefs.edit()
            .putString(
                "${name}_iv",
                iv
            )
            .putString(
                "${name}_ciphertext",
                ciphertext
            )
            .apply()
    }

    fun getString(
        name: String
    ): String? {

        return try {

            val ivText =
                prefs.getString(
                    "${name}_iv",
                    null
                ) ?: return null

            val ciphertextText =
                prefs.getString(
                    "${name}_ciphertext",
                    null
                ) ?: return null

            val iv =
                Base64.decode(
                    ivText,
                    Base64.NO_WRAP
                )

            val ciphertext =
                Base64.decode(
                    ciphertextText,
                    Base64.NO_WRAP
                )

            val key =
                keyStore.getKey(
                    keyAlias,
                    null
                ) as? SecretKey
                    ?: return null

            val cipher =
                Cipher.getInstance(
                    "AES/GCM/NoPadding"
                )

            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(
                    128,
                    iv
                )
            )

            val decrypted =
                cipher.doFinal(
                    ciphertext
                )

            String(
                decrypted,
                Charsets.UTF_8
            )

        } catch (
            t: Throwable
        ) {

            null
        }
    }

    fun contains(
        name: String
    ): Boolean {

        return getString(name) != null
    }

    fun remove(
        name: String
    ) {

        prefs.edit()
            .remove(
                "${name}_iv"
            )
            .remove(
                "${name}_ciphertext"
            )
            .apply()
    }
}