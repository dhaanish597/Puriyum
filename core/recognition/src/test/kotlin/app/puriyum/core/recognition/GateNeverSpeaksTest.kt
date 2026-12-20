package app.puriyum.core.recognition

import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import com.google.common.truth.Truth.assertThat
import java.lang.reflect.Modifier
import kotlin.test.Test

/**
 * Enforces INV-01 at the type level (source of truth 25.2 item 9): no recognition output type exposes
 * [SpeakAuthorization], and [SpeakAuthorization] has no public constructor.
 */
class GateNeverSpeaksTest {
    @Test
    fun `recognition outputs never expose SpeakAuthorization`() {
        val types =
            listOf(
                Candidate::class.java,
                GateDecision::class.java,
                GateDecision.Confident::class.java,
                GateDecision.Ambiguous::class.java,
                GateDecision.Reject::class.java,
                RecognitionOutcome::class.java,
                RecognitionOutcome.TooShort::class.java,
                RecognitionOutcome.Decided::class.java,
                ConfidenceGate::class.java,
                Recognizer::class.java,
                ScoreFusion::class.java,
                Calibrator::class.java,
                PersonalHead::class.java,
                HeadTrainer::class.java,
                TemplateStore::class.java,
            )
        for (type in types) {
            for (field in type.declaredFields) {
                assertThat(field.type).isNotEqualTo(SpeakAuthorization::class.java)
            }
            for (method in type.declaredMethods) {
                assertThat(method.returnType).isNotEqualTo(SpeakAuthorization::class.java)
            }
        }
    }

    @Test
    fun `SpeakAuthorization and PendingSafetyConfirmation cannot be constructed publicly`() {
        for (constructor in SpeakAuthorization::class.java.declaredConstructors) {
            if (!constructor.isSynthetic) assertThat(Modifier.isPublic(constructor.modifiers)).isFalse()
        }
        for (constructor in PendingSafetyConfirmation::class.java.declaredConstructors) {
            if (!constructor.isSynthetic) assertThat(Modifier.isPublic(constructor.modifiers)).isFalse()
        }
    }
}
