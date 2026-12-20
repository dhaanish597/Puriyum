package app.puriyum.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** [SettingsRepository] over a DataStore of preferences. Unknown or damaged values fall back to defaults. */
@Singleton
internal class DataStoreSettingsRepository
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
    ) : SettingsRepository {
        override val settings: Flow<Settings> = store.data.map(::toSettings)

        override suspend fun setOnboardingStep(step: OnboardingStep) = put(ONBOARDING_STEP, step.name)

        override suspend fun setUiLanguage(language: UiLanguage) = put(UI_LANGUAGE, language.tag)

        override suspend fun setVoiceOutput(output: VoiceOutput) = put(VOICE_OUTPUT, output.name)

        override suspend fun setSpeechRate(rate: Float) =
            put(SPEECH_RATE, normalizeSpeechRate(rate))

        override suspend fun setDwellEnabled(enabled: Boolean) = put(DWELL_ENABLED, enabled)

        override suspend fun setDwellMs(millis: Int) =
            put(DWELL_MS, millis.coerceIn(Settings.MIN_DWELL_MS, Settings.MAX_DWELL_MS))

        override suspend fun setHistoryAutoDelete(enabled: Boolean) = put(HISTORY_AUTO_DELETE, enabled)

        override suspend fun setNnapiAllowed(allowed: Boolean) = put(NNAPI_ALLOWED, allowed)

        override suspend fun setAcceleratorChoice(choice: AcceleratorChoice?) {
            store.edit { prefs ->
                if (choice == null) {
                    prefs.remove(ACCELERATOR_CHOICE)
                } else {
                    prefs[ACCELERATOR_CHOICE] = Json.encodeToString(AcceleratorChoiceJson.serializer(), choice.toJson())
                }
            }
        }

        override suspend fun setCaregiverPin(
            hash: String,
            salt: String,
        ) {
            store.edit { prefs ->
                prefs[PIN_HASH] = hash
                prefs[PIN_SALT] = salt
                prefs[PIN_FAIL_COUNT] = 0
                prefs[PIN_LOCKED_UNTIL] = 0L
            }
        }

        override suspend fun setPinState(
            failCount: Int,
            lockedUntil: Long,
        ) {
            store.edit { prefs ->
                prefs[PIN_FAIL_COUNT] = failCount.coerceAtLeast(0)
                prefs[PIN_LOCKED_UNTIL] = lockedUntil.coerceAtLeast(0L)
            }
        }

        override suspend fun clear() {
            store.edit { it.clear() }
        }

        private suspend fun <T> put(
            key: Preferences.Key<T>,
            value: T,
        ) {
            store.edit { it[key] = value }
        }

        private fun toSettings(prefs: Preferences): Settings {
            val defaults = Settings()
            return Settings(
                onboardingStep = prefs[ONBOARDING_STEP].toEnum(defaults.onboardingStep),
                uiLanguage = UiLanguage.entries.firstOrNull { it.tag == prefs[UI_LANGUAGE] } ?: defaults.uiLanguage,
                voiceOutput = prefs[VOICE_OUTPUT].toEnum(defaults.voiceOutput),
                speechRate = normalizeSpeechRate(prefs[SPEECH_RATE] ?: defaults.speechRate),
                dwellEnabled = prefs[DWELL_ENABLED] ?: defaults.dwellEnabled,
                dwellMs = (prefs[DWELL_MS] ?: defaults.dwellMs).coerceIn(Settings.MIN_DWELL_MS, Settings.MAX_DWELL_MS),
                historyAutoDelete = prefs[HISTORY_AUTO_DELETE] ?: defaults.historyAutoDelete,
                caregiverPinHash = prefs[PIN_HASH],
                caregiverPinSalt = prefs[PIN_SALT],
                pinFailCount = prefs[PIN_FAIL_COUNT] ?: 0,
                pinLockedUntil = prefs[PIN_LOCKED_UNTIL] ?: 0L,
                nnapiAllowed = prefs[NNAPI_ALLOWED] ?: defaults.nnapiAllowed,
                acceleratorChoice = prefs[ACCELERATOR_CHOICE]?.let(::decodeChoice),
            )
        }

        private fun decodeChoice(text: String): AcceleratorChoice? =
            runCatching { Json.decodeFromString(AcceleratorChoiceJson.serializer(), text).toChoice() }.getOrNull()

        private companion object {
            val ONBOARDING_STEP = stringPreferencesKey("onboardingStep")
            val UI_LANGUAGE = stringPreferencesKey("uiLanguage")
            val VOICE_OUTPUT = stringPreferencesKey("voiceOutput")
            val SPEECH_RATE = floatPreferencesKey("speechRate")
            val DWELL_ENABLED = booleanPreferencesKey("dwellEnabled")
            val DWELL_MS = intPreferencesKey("dwellMs")
            val HISTORY_AUTO_DELETE = booleanPreferencesKey("historyAutoDelete")
            val PIN_HASH = stringPreferencesKey("caregiverPinHash")
            val PIN_SALT = stringPreferencesKey("caregiverPinSalt")
            val PIN_FAIL_COUNT = intPreferencesKey("pinFailCount")
            val PIN_LOCKED_UNTIL = longPreferencesKey("pinLockedUntil")
            val NNAPI_ALLOWED = booleanPreferencesKey("nnapiAllowed")
            val ACCELERATOR_CHOICE = stringPreferencesKey("acceleratorChoice")
        }
    }

private fun normalizeSpeechRate(rate: Float): Float =
    if (rate.isNaN()) {
        Settings.DEFAULT_SPEECH_RATE
    } else {
        rate.coerceIn(Settings.MIN_SPEECH_RATE, Settings.MAX_SPEECH_RATE)
    }

private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    enumValues<E>().firstOrNull { it.name == this } ?: default

@Serializable
private data class AcceleratorChoiceJson(
    val provider: String,
    val appVersion: String,
    val device: String,
) {
    fun toChoice(): AcceleratorChoice =
        AcceleratorChoice(ExecutionProvider.valueOf(provider), appVersion, device)
}

private fun AcceleratorChoice.toJson(): AcceleratorChoiceJson = AcceleratorChoiceJson(provider.name, appVersion, device)
