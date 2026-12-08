package com.example.promo70.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.example.promo70.model.AuthSession

internal const val SECURE_AUTH_SESSION_FILE = "secure_auth_session.pb"
internal const val USER_PREFERENCES_NAME = "user_preferences"

/**
 * Singleton de Jetpack DataStore cifrado con Android Keystore para tokens y datos de sesión.
 * Reemplaza de forma segura y asíncrona a EncryptedSharedPreferences.
 */
val Context.authSessionDataStore: DataStore<AuthSession> by dataStore(
    fileName = SECURE_AUTH_SESSION_FILE,
    serializer = EncryptedAuthSessionSerializer(),
    corruptionHandler = ReplaceFileCorruptionHandler { AuthSession() }
)

/**
 * Singleton de Preferences DataStore para preferencias generales no sensibles de la app.
 */
val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = USER_PREFERENCES_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)
