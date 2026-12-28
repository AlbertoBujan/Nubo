package com.nubo.nubo.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.nubo.nubo.data.local.FlutterPreferencesMigration.Companion.FLUTTER_LOCATIONS_KEY
import com.nubo.nubo.data.local.FlutterPreferencesMigration.Companion.FLUTTER_PREFS
import com.nubo.nubo.data.local.FlutterPreferencesMigration.Companion.LIST_PREFIX
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/** Un corte a mitad de la migración desde Flutter no puede costar las ciudades. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InterruptedMigrationTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val migration = FlutterPreferencesMigration(context)

    /** Un disco que falla al escribir mientras [broken] sea cierto. */
    private inner class FlakyStore : DataStore<Preferences> {
        var broken = true
        private val real =
            PreferenceDataStoreFactory.create { folder.root.resolve("test.preferences_pb") }

        override val data get() = real.data

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            if (broken) throw IOException("disco lleno")
            return real.updateData(transform)
        }
    }

    @Test
    fun `si falla el guardado, el siguiente arranque lo reintenta`() = runBlocking {
        context.getSharedPreferences(FLUTTER_PREFS, Context.MODE_PRIVATE).edit()
            .putString(FLUTTER_LOCATIONS_KEY, """$LIST_PREFIX!["15030|A Coruña","28079|Madrid"]""")
            .commit()
        val store = FlakyStore()
        val names = listOf("A Coruña", "Madrid")

        assertEquals(names, WeatherStorage(context, store).loadLocations().map { it.nombre })
        assertEquals(false, migration.isDone())

        store.broken = false
        assertEquals(names, WeatherStorage(context, store).loadLocations().map { it.nombre })
        assertTrue(migration.isDone())
        assertEquals(names, WeatherStorage(context, store).loadLocations().map { it.nombre })
    }

    @Test
    fun `sin nada que rescatar se da por hecha`() = runBlocking {
        val store = FlakyStore()

        assertTrue(WeatherStorage(context, store).loadLocations().isEmpty())
        assertTrue(migration.isDone())
    }
}
