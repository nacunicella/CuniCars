package com.cunicella.cunicars.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.store by preferencesDataStore("cunicars")

/** Cómo se ve la app: lo que diga el usuario de Traccar, o forzado desde Ajustes. */
enum class ModePref { AUTO, SIMPLE, FULL }

data class Saved(val url: String, val email: String, val token: String?, val mode: ModePref)

/** Lo único que se guarda en el teléfono: servidor, email, token de sesión y el modo. Nunca la contraseña. */
class Store(private val ctx: Context) {
    private val kUrl = stringPreferencesKey("url")
    private val kEmail = stringPreferencesKey("email")
    private val kToken = stringPreferencesKey("token")
    private val kMode = stringPreferencesKey("mode")

    suspend fun read(defaultUrl: String): Saved {
        val p = ctx.store.data.first()
        return Saved(
            url = p[kUrl] ?: defaultUrl,
            email = p[kEmail] ?: "",
            token = p[kToken],
            mode = p[kMode]?.let { runCatching { ModePref.valueOf(it) }.getOrNull() } ?: ModePref.AUTO,
        )
    }

    suspend fun saveLogin(url: String, email: String, token: String?) = ctx.store.edit {
        it[kUrl] = url; it[kEmail] = email
        if (token != null) it[kToken] = token else it.remove(kToken)
    }

    suspend fun clearToken() = ctx.store.edit { it.remove(kToken) }
    suspend fun saveMode(m: ModePref) = ctx.store.edit { it[kMode] = m.name }
}
