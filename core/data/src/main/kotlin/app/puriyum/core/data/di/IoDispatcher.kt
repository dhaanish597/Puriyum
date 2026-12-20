package app.puriyum.core.data.di

import javax.inject.Qualifier

/** Qualifier for the coroutine dispatcher used for blocking disk and crypto work. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class IoDispatcher
