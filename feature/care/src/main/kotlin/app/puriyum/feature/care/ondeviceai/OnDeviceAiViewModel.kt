package app.puriyum.feature.care.ondeviceai

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.data.usecase.LearningCopy
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.data.usecase.ModelJsonCodec
import app.puriyum.core.ml.LatencyRingBuffer
import app.puriyum.core.ml.LatencyStage
import app.puriyum.core.ml.LatencyStats
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.speech.CaptionEngine
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.speech.TtsStatus
import app.puriyum.feature.care.DeviceInfoProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One stage row in the latency breakdown card. */
@Immutable
public data class LatencyStageRow(
    val stage: LatencyStage,
    val stats: LatencyStats?,
)

/** Immutable read-only UI state for P1 `OnDeviceAiScreen`. */
@Immutable
public data class OnDeviceAiUiState(
    val deviceLabel: String = "",
    val socInfo: String = "",
    val encoderId: String? = null,
    val provider: ExecutionProvider = ExecutionProvider.NONE,
    val learningLocation: LearningLocation = LearningLocation.THIS_PHONE,
    val modelVersion: Int? = null,
    val phraseCount: Int? = null,
    val lastTrainDurationMs: Long? = null,
    val lastEncodeDurationMs: Long? = null,
    val captionAvailability: CaptionAvailability = CaptionAvailability.CHECKING,
    val ttsStatus: TtsStatus = TtsStatus.INITIALIZING,
    val latencies: ImmutableList<LatencyStageRow> = persistentListOf(),
)

/**
 * Exposes read-only diagnostics for the `OnDeviceAi` panel (source of truth section 17 and 5.2).
 * Never fakes metrics: unmeasured values remain `null` and are rendered as "Not yet measured".
 */
@HiltViewModel
public class OnDeviceAiViewModel
    @Inject
    constructor(
        private val deviceInfoProvider: DeviceInfoProvider,
        private val encoderProvider: EncoderProvider,
        private val voiceModelRepository: VoiceModelRepository,
        private val latencyRingBuffer: LatencyRingBuffer,
        private val captionEngine: CaptionEngine,
        private val speechOutput: SpeechOutput,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(initialSnapshot())
        public val uiState: StateFlow<OnDeviceAiUiState> = _uiState.asStateFlow()

        init {
            observeDiagnostics()
        }

        private fun initialSnapshot(): OnDeviceAiUiState {
            val device = deviceInfoProvider.get()
            val accel = encoderProvider.currentAccelerator()
            return OnDeviceAiUiState(
                deviceLabel = "${device.manufacturer} ${device.model}".trim(),
                socInfo = device.socInfo,
                provider = accel.provider,
                learningLocation = LearningCopy.locationFor(accel),
                latencies = readLatencies(),
            )
        }

        private fun observeDiagnostics() {
            viewModelScope.launch {
                combine(
                    voiceModelRepository.observeActive(),
                    captionEngine.availability,
                    speechOutput.ttsStatus,
                ) { model, captions, tts ->
                    Triple(model, captions, tts)
                }.collect { (model, captions, tts) ->
                    val accel = encoderProvider.currentAccelerator()
                    val metrics = model?.metrics?.let(ModelJsonCodec::decodeMetrics)
                    _uiState.update {
                        it.copy(
                            encoderId = model?.encoderId ?: metrics?.encoderId,
                            provider = accel.provider,
                            learningLocation = LearningCopy.locationFor(accel),
                            modelVersion = model?.version,
                            phraseCount = metrics?.phraseCount ?: model?.phraseOrder?.size,
                            lastTrainDurationMs = metrics?.trainDurationMs,
                            lastEncodeDurationMs = metrics?.encodeDurationMs,
                            captionAvailability = captions,
                            ttsStatus = tts,
                            latencies = readLatencies(),
                        )
                    }
                }
            }
        }

        private fun readLatencies(): ImmutableList<LatencyStageRow> =
            LatencyStage.entries
                .map { stage -> LatencyStageRow(stage, latencyRingBuffer.stats(stage)) }
                .toImmutableList()
    }
