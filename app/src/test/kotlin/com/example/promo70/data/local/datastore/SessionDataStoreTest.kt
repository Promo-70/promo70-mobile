package com.example.promo70.data.local.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioSerializer
import androidx.datastore.core.okio.OkioStorage
import com.example.promo70.data.local.security.CryptoManager
import com.example.promo70.data.repository.DataStoreSessionRepository
import com.example.promo70.model.AuthSession
import java.io.File
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SessionDataStoreTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    private class JvmAesGcmCryptoManager : CryptoManager {
        private val secretKey: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()
        private val secureRandom = SecureRandom()

        override fun encrypt(bytes: ByteArray): ByteArray {
            val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(bytes)
            return byteArrayOf(iv.size.toByte()) + iv + encrypted
        }

        override fun decrypt(bytes: ByteArray): ByteArray {
            if (bytes.size <= 1) throw GeneralSecurityException("Truncated payload")
            val ivSize = bytes[0].toInt() and 0xFF
            if (ivSize <= 0 || bytes.size <= 1 + ivSize) {
                throw GeneralSecurityException("Invalid IV size")
            }
            val iv = bytes.copyOfRange(1, 1 + ivSize)
            val ciphertext = bytes.copyOfRange(1 + ivSize, bytes.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            return cipher.doFinal(ciphertext)
        }
    }

    private fun createTestDataStore(
        file: File,
        scope: CoroutineScope,
        cryptoManager: CryptoManager = JvmAesGcmCryptoManager()
    ): DataStore<AuthSession> {
        val delegate = EncryptedAuthSessionSerializer(cryptoManager = cryptoManager)
        val okioAdapter = object : OkioSerializer<AuthSession> {
            override val defaultValue: AuthSession = delegate.defaultValue

            override suspend fun readFrom(source: BufferedSource): AuthSession =
                delegate.readFrom(source.inputStream())

            override suspend fun writeTo(t: AuthSession, sink: BufferedSink) {
                delegate.writeTo(t, sink.outputStream())
            }
        }

        return DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = okioAdapter,
                producePath = { file.toOkioPath() }
            ),
            corruptionHandler = ReplaceFileCorruptionHandler { AuthSession() },
            scope = scope
        )
    }

    @Test
    fun saveSession_encryptsDataOnDisk_andReadsBackCorrectly() = runTest {
        val file = File(tmpFolder.newFolder(), "test_secure_session.pb")
        val dataStoreScope = TestScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val dataStore = createTestDataStore(file = file, scope = dataStoreScope)
        val repository = DataStoreSessionRepository(dataStore)

        val expected = AuthSession(
            accessToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.secret",
            refreshToken = "refresh_secret_token_99",
            userId = "user-70",
            expiresAtEpochMillis = 1_900_000_000_000L
        )

        repository.saveSession(expected)

        val restored = repository.sessionFlow.first()
        assertEquals(expected, restored)
        assertTrue(restored.isAuthenticated)

        // Verificar que los tokens NO estén en texto plano en el archivo físico
        val rawDiskContent = file.readBytes().decodeToString()
        assertFalse(rawDiskContent.contains("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"))
        assertFalse(rawDiskContent.contains("refresh_secret_token_99"))
    }

    @Test
    fun updateTokensAndClearSession_updatesStateAtomically() = runTest {
        val file = File(tmpFolder.newFolder(), "test_update_session.pb")
        val dataStoreScope = TestScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val dataStore = createTestDataStore(file = file, scope = dataStoreScope)
        val repository = DataStoreSessionRepository(dataStore)

        repository.saveSession(
            AuthSession(
                accessToken = "old_access",
                refreshToken = "keep_refresh",
                userId = "user-1"
            )
        )

        repository.updateTokens(accessToken = "new_access")
        val updated = repository.sessionFlow.first()
        assertEquals("new_access", updated.accessToken)
        assertEquals("keep_refresh", updated.refreshToken)
        assertEquals("user-1", updated.userId)

        repository.clearSession()
        val cleared = repository.sessionFlow.first()
        assertFalse(cleared.isAuthenticated)
        assertNull(cleared.accessToken)
    }

    @Test
    fun persistsRefreshTokenAndExpiry() = runTest {
        val file = File(tmpFolder.newFolder(), "test_refresh_session.pb")
        val dataStoreScope = TestScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val repository = DataStoreSessionRepository(createTestDataStore(file = file, scope = dataStoreScope))

        repository.saveSession(
            AuthSession(accessToken = "a", refreshToken = "r", refreshExpiresAtEpochMillis = 123L)
        )

        val restored = repository.sessionFlow.first()
        assertEquals("r", restored.refreshToken)
        assertEquals(123L, restored.refreshExpiresAtEpochMillis)
    }

    @Test
    fun decodesLegacySessionWithoutNewFields() = runTest {
        val crypto = JvmAesGcmCryptoManager()
        val serializer = EncryptedAuthSessionSerializer(cryptoManager = crypto)
        val legacyBytes = crypto.encrypt("""{"accessToken":"a","userId":"u"}""".encodeToByteArray())

        val decoded = serializer.readFrom(legacyBytes.inputStream())

        assertEquals("a", decoded.accessToken)
        assertNull(decoded.refreshExpiresAtEpochMillis)
    }

    @Test
    fun updateTokens_keepsRefreshExpiryWhenNull() = runTest {
        val file = File(tmpFolder.newFolder(), "test_keep_refresh_expiry.pb")
        val dataStoreScope = TestScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val repository = DataStoreSessionRepository(createTestDataStore(file = file, scope = dataStoreScope))
        repository.saveSession(
            AuthSession(accessToken = "a", refreshToken = "r", refreshExpiresAtEpochMillis = 999L)
        )

        repository.updateTokens("a2", null, null, null)

        val updated = repository.sessionFlow.first()
        assertEquals("a2", updated.accessToken)
        assertEquals("r", updated.refreshToken)
        assertEquals(999L, updated.refreshExpiresAtEpochMillis)
    }

    @Test
    fun hasRemoteTokens_falseForDemoSession() {
        assertFalse(AuthSession(accessToken = "karsys_jwt_x", refreshToken = "karsys_refresh_x").hasRemoteTokens)
        assertFalse(AuthSession(accessToken = "a").hasRemoteTokens)
        assertTrue(AuthSession(accessToken = "a", refreshToken = "r").hasRemoteTokens)
    }

    @Test
    fun corruptedFile_recoversGracefullyWithEmptySession() = runTest {
        val file = tmpFolder.newFile("test_corrupted_session.pb")
        file.writeBytes(byteArrayOf(0x0C, 0x01, 0x02, 0x03, 0x04))

        val dataStoreScope = TestScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val dataStore = createTestDataStore(file = file, scope = dataStoreScope)
        val repository = DataStoreSessionRepository(dataStore)

        val recovered = repository.sessionFlow.first()
        assertEquals(AuthSession(), recovered)
        assertFalse(recovered.isAuthenticated)
    }
}
