package com.elmasviralrd.viralcutai.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "viralcut_settings")

/**
 * Ajustes persistentes (DataStore, solo en el teléfono del usuario).
 *
 * - serverUrl: URL base del servidor ViralCut AI (Render). SIN valor por
 *   defecto: no se inventa ninguna URL. Vacía = funciones de IA no disponibles.
 * - basicAuthUser / basicAuthPass: opcionales; el servidor en producción
 *   exige APP_USERNAME/APP_PASSWORD (Basic auth). Se guardan solo en local.
 * - clipDuration: "30" | "60" | "90" | "auto" (valores aceptados por el servidor).
 * - durationChoice: opción de la UI que eligió el usuario
 *   ("auto" | "30" | "range_30_60" | "range_60_90" | "up_to_3min" | "custom").
 *   Dos opciones pueden compartir el mismo clipDuration (p. ej. "auto"),
 *   así que se guarda por separado; "" = ajuste viejo sin elegir (se
 *   deriva de clipDuration).
 * - customDurationSeconds: segundos pedidos en la opción Personalizada
 *   (se envía el valor 30/60/90 más cercano).
 * - realityMode: modo Reality Viral (español dominicano/caribeño).
 * - economyMode: reduce datos (no subir videos enormes por datos móviles
 *   sin avisar, descargas solo por Wi-Fi cuando sea posible).
 * - defaultAspect: "9:16" | "16:9" | "1:1" | "4:5" para exportación local.
 * - speed12: aplicar velocidad 1.2x al exportar en local (regla de El Más Viral RD).
 */
data class AppSettings(
    val serverUrl: String = "",
    val basicAuthUser: String = "",
    val basicAuthPass: String = "",
    val clipDuration: String = "auto",
    val durationChoice: String = "",
    val customDurationSeconds: Int = 45,
    val realityMode: Boolean = true,
    val economyMode: Boolean = false,
    val defaultAspect: String = "9:16",
    val speed12: Boolean = false
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val BASIC_USER = stringPreferencesKey("basic_user")
        val BASIC_PASS = stringPreferencesKey("basic_pass")
        val CLIP_DURATION = stringPreferencesKey("clip_duration")
        val DURATION_CHOICE = stringPreferencesKey("duration_choice")
        val CUSTOM_DURATION_SECONDS = intPreferencesKey("custom_duration_seconds")
        val REALITY_MODE = booleanPreferencesKey("reality_mode")
        val ECONOMY_MODE = booleanPreferencesKey("economy_mode")
        val DEFAULT_ASPECT = stringPreferencesKey("default_aspect")
        val SPEED_12 = booleanPreferencesKey("speed_12")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            serverUrl = prefs[Keys.SERVER_URL].orEmpty().trim().trimEnd('/'),
            basicAuthUser = prefs[Keys.BASIC_USER].orEmpty(),
            basicAuthPass = prefs[Keys.BASIC_PASS].orEmpty(),
            clipDuration = prefs[Keys.CLIP_DURATION] ?: "auto",
            durationChoice = prefs[Keys.DURATION_CHOICE].orEmpty(),
            customDurationSeconds = prefs[Keys.CUSTOM_DURATION_SECONDS] ?: 45,
            realityMode = prefs[Keys.REALITY_MODE] ?: true,
            economyMode = prefs[Keys.ECONOMY_MODE] ?: false,
            defaultAspect = prefs[Keys.DEFAULT_ASPECT] ?: "9:16",
            speed12 = prefs[Keys.SPEED_12] ?: false
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings, current: AppSettings) {
        val next = transform(current)
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = next.serverUrl
            prefs[Keys.BASIC_USER] = next.basicAuthUser
            prefs[Keys.BASIC_PASS] = next.basicAuthPass
            prefs[Keys.CLIP_DURATION] = next.clipDuration
            prefs[Keys.DURATION_CHOICE] = next.durationChoice
            prefs[Keys.CUSTOM_DURATION_SECONDS] = next.customDurationSeconds
            prefs[Keys.REALITY_MODE] = next.realityMode
            prefs[Keys.ECONOMY_MODE] = next.economyMode
            prefs[Keys.DEFAULT_ASPECT] = next.defaultAspect
            prefs[Keys.SPEED_12] = next.speed12
        }
    }
}
