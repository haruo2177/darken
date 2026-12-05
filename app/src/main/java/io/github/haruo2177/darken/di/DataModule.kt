package io.github.haruo2177.darken.di

import android.content.ComponentName
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.haruo2177.darken.service.DimAccessibilityService
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** アプリのプロセスが続く間だけ動くコルーチンスコープ。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** Darken のユーザー補助サービス名（有効一覧に書く `pkg/cls` の完全な形）。 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DarkenServiceId

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 同じファイルに DataStore を 2 つ作ると壊れるので、必ずここで 1 つだけ作る。 */
    @Provides
    @Singleton
    fun provideDimSettingsDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            // ファイルが壊れていたら、既定値から始め直す
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { context.preferencesDataStoreFile("dim_settings") },
        )

    /** クラス名から作るので、名前を変えても一覧に書く文字列がずれない。 */
    @Provides
    @DarkenServiceId
    fun provideDarkenServiceId(@ApplicationContext context: Context): String =
        ComponentName(context, DimAccessibilityService::class.java).flattenToString()
}
