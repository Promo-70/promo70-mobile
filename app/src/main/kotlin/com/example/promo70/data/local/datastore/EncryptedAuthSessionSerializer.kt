package com.example.promo70.data.local.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.example.promo70.data.local.security.AndroidKeyStoreCryptoManager
import com.example.promo70.data.local.security.CryptoManager
import com.example.promo70.model.AuthSession
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Serializer tipado de Jetpack DataStore que cifra/descifra [AuthSession] con [CryptoManager].
 */
class EncryptedAuthSessionSerializer(
    private val cryptoManager: CryptoManager = AndroidKeyStoreCryptoManager(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
) : Serializer<AuthSession> {

    override val defaultValue: AuthSession = AuthSession()

    override suspend fun readFrom(input: InputStream): AuthSession {
        val encryptedBytes = withContext(Dispatchers.IO) {
            input.readBytes()
        }
        if (encryptedBytes.isEmpty()) {
            return defaultValue
        }

        return try {
            val decryptedBytes = cryptoManager.decrypt(encryptedBytes)
            json.decodeFromString(
                deserializer = AuthSession.serializer(),
                string = decryptedBytes.decodeToString()
            )
        } catch (e: SerializationException) {
            throw CorruptionException("Error al deserializar AuthSession desde DataStore.", e)
        } catch (e: GeneralSecurityException) {
            throw CorruptionException("Error al descifrar AuthSession desde DataStore.", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Datos inválidos en AuthSession de DataStore.", e)
        }
    }

    override suspend fun writeTo(t: AuthSession, output: OutputStream) {
        val jsonBytes = json.encodeToString(
            serializer = AuthSession.serializer(),
            value = t
        ).encodeToByteArray()
        val encryptedBytes = cryptoManager.encrypt(jsonBytes)
        withContext(Dispatchers.IO) {
            output.write(encryptedBytes)
        }
    }
}
