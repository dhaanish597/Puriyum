package app.puriyum.feature.care

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.puriyum.core.data.pin.CaregiverPin
import app.puriyum.core.data.pin.PinAttempt
import app.puriyum.core.data.usecase.TrainVoiceModelUseCase
import app.puriyum.core.data.wipe.WipeAllDataUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/** Hilt bindings connecting Care feature seams to `:core:data`, Android APIs, and transfer helpers. */
@Module
@InstallIn(SingletonComponent::class)
internal object CareModule {
    @Provides
    fun provideVoiceModelTrainer(useCase: TrainVoiceModelUseCase): VoiceModelTrainer =
        VoiceModelTrainer { useCase.execute() }

    @Provides
    fun provideDataWiper(useCase: WipeAllDataUseCase): DataWiper = DataWiper { useCase() }

    @Provides
    fun provideCaregiverPinVerifier(caregiverPin: CaregiverPin): CaregiverPinVerifier =
        object : CaregiverPinVerifier {
            override suspend fun setPin(pin: String): Boolean = caregiverPin.setPin(pin)

            override suspend fun attempt(pin: String): PinAttempt = caregiverPin.attempt(pin)
        }

    @Provides
    fun provideModelBundleExporter(transfer: CareBundleTransfer): ModelBundleExporter = transfer

    @Provides
    fun provideModelBundleImporter(transfer: CareBundleTransfer): ModelBundleImporter = transfer

    @Provides
    fun providePermissionInspector(
        @ApplicationContext context: Context,
    ): PermissionInspector =
        PermissionInspector {
            readRequestedPermissions(context)
        }

    @Provides
    fun provideDeviceInfoProvider(): DeviceInfoProvider =
        DeviceInfoProvider {
            val soc =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                        .filter { it.isNotBlank() && it != Build.UNKNOWN }
                        .joinToString(" ")
                        .ifBlank { Build.HARDWARE }
                } else {
                    Build.HARDWARE
                }
            DeviceInfo(
                sdkInt = Build.VERSION.SDK_INT,
                manufacturer = Build.MANUFACTURER,
                model = Build.MODEL,
                socInfo = soc,
            )
        }

    @Suppress("DEPRECATION")
    private fun readRequestedPermissions(context: Context): List<String> {
        val pm = context.packageManager
        val pkgName = context.packageName
        val info =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                pm.getPackageInfo(pkgName, PackageManager.GET_PERMISSIONS)
            }
        return info.requestedPermissions
            ?.toList()
            ?.sorted()
            .orEmpty()
    }
}
