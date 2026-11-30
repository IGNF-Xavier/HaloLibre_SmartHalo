package org.halolibre.app

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.test.core.app.ApplicationProvider
import org.halolibre.app.health.HealthExport
import org.halolibre.core.Fix
import org.halolibre.core.RideRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Construit les enregistrements avec la vraie bibliothèque Santé Connect, qui contrôle leur cohérence.
 * Leur réception par les autres applications ne peut se vérifier que sur un téléphone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SanteTest {
    private val export = HealthExport(ApplicationProvider.getApplicationContext())

    /** Dix minutes plein nord en montant. */
    private val ride = RideRecorder().apply {
        for (s in 0..600) add(Fix(1_795_000_000_000L + s * 1000L, 48.85 + s * 0.00005, 2.35, 40.0 + s * 0.1, 5.0, 5.56))
    }

    @Test fun toutAutorise() {
        val records = export.records(42, ride, 70, HealthExport.PERMISSIONS, 1)
        assertEquals(
            listOf(
                ExerciseSessionRecord::class, DistanceRecord::class, SpeedRecord::class, ElevationGainedRecord::class,
                TotalCaloriesBurnedRecord::class,
            ),
            records.map { it::class },
        )
        val session = records.first() as ExerciseSessionRecord
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_BIKING, session.exerciseType)
        val route = (session.exerciseRouteResult as ExerciseRouteResult.Data).exerciseRoute
        assertTrue(route.route.size > 500)
        assertEquals(ride.stats.distance, (records[1] as DistanceRecord).distance.inMeters, 0.1)
        assertEquals(records.size, records.map { it.metadata.clientRecordId }.toSet().size)
    }

    @Test fun seuleLaSeanceEstAutorisee() {
        val only = setOf(HealthPermission.getWritePermission(ExerciseSessionRecord::class))
        val records = export.records(42, ride, 70, only, 1)
        assertEquals(1, records.size)
        assertTrue((records.single() as ExerciseSessionRecord).exerciseRouteResult is ExerciseRouteResult.NoData)
    }

    @Test fun sansPoidsPasDeCalories() {
        val records = export.records(42, ride, 0, HealthExport.PERMISSIONS, 1)
        assertTrue(records.none { it is TotalCaloriesBurnedRecord })
    }
}
