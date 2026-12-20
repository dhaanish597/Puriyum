package app.puriyum.core.data.usecase

import app.puriyum.core.model.AcceleratorInfo

/**
 * Honest copy bucket describing where voice learning and encoding run (INV-09, source of truth 17).
 *
 * UI layers map these values to localized string resources in `values/` and `values-ta/`.
 */
public enum class LearningLocation {
    /** An NPU or GPU delegate is active ("on the AI chip"). */
    AI_CHIP,

    /** CPU, XNNPACK, or MFCC-only fallback is active ("on this phone"). */
    THIS_PHONE,
}

/**
 * Maps [AcceleratorInfo] to the honest [LearningLocation] copy bucket (INV-09).
 */
public object LearningCopy {
    /**
     * Returns [LearningLocation.AI_CHIP] only when [accelerator] is accelerated;
     * otherwise [LearningLocation.THIS_PHONE].
     */
    public fun locationFor(accelerator: AcceleratorInfo): LearningLocation =
        if (accelerator.isAccelerated) LearningLocation.AI_CHIP else LearningLocation.THIS_PHONE
}
