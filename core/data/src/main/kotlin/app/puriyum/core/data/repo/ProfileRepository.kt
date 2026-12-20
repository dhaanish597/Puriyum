package app.puriyum.core.data.repo

import app.puriyum.core.data.db.ProfileDao
import app.puriyum.core.data.db.ProfileEntity
import app.puriyum.core.model.SetupBy
import app.puriyum.core.model.UiLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * The person's profile.
 *
 * @property displayName Name shown on screen, or null.
 * @property uiLanguage Interface language chosen at setup.
 * @property setupBy Who set the app up.
 * @property consentAt When consent was given, epoch milliseconds.
 * @property consentTextVersion Version of the consent text that was accepted.
 * @property createdAt When the profile was created, epoch milliseconds.
 */
public data class Profile(
    val displayName: String?,
    val uiLanguage: UiLanguage,
    val setupBy: SetupBy,
    val consentAt: Long,
    val consentTextVersion: Int,
    val createdAt: Long,
)

/** Stores the single profile. */
public interface ProfileRepository {
    /** The profile, or null before setup. */
    public fun observe(): Flow<Profile?>

    /** The profile now, or null before setup. */
    public suspend fun get(): Profile?

    /** Creates or replaces the profile. */
    public suspend fun save(profile: Profile)
}

internal class RoomProfileRepository
    @Inject
    constructor(
        private val dao: ProfileDao,
    ) : ProfileRepository {
        override fun observe(): Flow<Profile?> = dao.observe().map { it?.toModel() }

        override suspend fun get(): Profile? = dao.get()?.toModel()

        override suspend fun save(profile: Profile) {
            dao.upsert(
                ProfileEntity(
                    displayName = profile.displayName,
                    uiLanguage = profile.uiLanguage.tag,
                    setupBy = profile.setupBy.name,
                    consentAt = profile.consentAt,
                    consentTextVersion = profile.consentTextVersion,
                    createdAt = profile.createdAt,
                ),
            )
        }

        private fun ProfileEntity.toModel(): Profile =
            Profile(
                displayName = displayName,
                uiLanguage = UiLanguage.entries.firstOrNull { it.tag == uiLanguage } ?: UiLanguage.TA,
                setupBy = SetupBy.entries.firstOrNull { it.name == setupBy } ?: SetupBy.SELF,
                consentAt = consentAt,
                consentTextVersion = consentTextVersion,
                createdAt = createdAt,
            )
    }
