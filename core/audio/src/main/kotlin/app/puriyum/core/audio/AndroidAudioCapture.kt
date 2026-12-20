package app.puriyum.core.audio

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import javax.inject.Inject
import javax.inject.Singleton

/** Production [AudioCapture]: `AudioRecord` on `Dispatchers.IO`. See [AudioCapture] for the INV-08 contract. */
@Singleton
public class AndroidAudioCapture private constructor(
    private val delegate: PcmAudioCapture,
) : AudioCapture by delegate {
    @Inject
    public constructor(
        @ApplicationContext context: Context,
    ) : this(
        PcmAudioCapture(AudioRecordPcmSourceFactory(context), Dispatchers.IO),
    )
}
