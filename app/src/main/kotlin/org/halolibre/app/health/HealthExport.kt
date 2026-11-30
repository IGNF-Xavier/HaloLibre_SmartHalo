package org.halolibre.app.health

import org.halolibre.core.tr
import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Velocity
import org.halolibre.core.RideRecorder
import org.halolibre.core.elevationGain
import org.halolibre.core.estimateKcal
import java.time.Instant
import java.time.ZoneId

enum class HealthStatus { AVAILABLE, NEEDS_INSTALL, UNSUPPORTED }

/**
 * Écrit une sortie dans Santé Connect avec les types standard : séance de vélo et tracé, distance,
 * vitesse, dénivelé, et dépense estimée si le poids est renseigné. Ce sont les applications
 * destinataires qui décident de ce qu'elles reprennent.
 */
class HealthExport(private val context: Context) {
    fun status(): HealthStatus = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthStatus.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_INSTALL
        else -> HealthStatus.UNSUPPORTED
    }

    private val client get() = HealthConnectClient.getOrCreate(context)

    suspend fun granted(): Set<String> =
        if (status() != HealthStatus.AVAILABLE) emptySet() else client.permissionController.getGrantedPermissions()

    /** La séance est le minimum ; le reste est ajouté selon ce qui est autorisé. */
    suspend fun canWrite() = HealthPermission.getWritePermission(ExerciseSessionRecord::class) in granted()

    suspend fun send(id: Long, ride: RideRecorder, weightKg: Int) {
        client.insertRecords(records(id, ride, weightKg, granted(), System.currentTimeMillis()))
    }

    /** Les enregistrements d'une sortie, limités aux types [allowed]. */
    fun records(id: Long, ride: RideRecorder, weightKg: Int, allowed: Set<String>, version: Long): List<Record> {
        val samples = ride.samples
        require(samples.size >= 2) { tr("sortie trop courte", "ride too short") }
        fun may(type: kotlin.reflect.KClass<out Record>) = HealthPermission.getWritePermission(type) in allowed
        check(may(ExerciseSessionRecord::class)) { tr("autorisation d'écrire les exercices manquante", "missing permission to write exercise sessions") }

        val start = Instant.ofEpochMilli(samples.first().fix.time)
        val end = Instant.ofEpochMilli(samples.last().fix.time + 1000)
        val rules = ZoneId.systemDefault().rules
        val startOffset = rules.getOffset(start)
        val endOffset = rules.getOffset(end)
        // L'identifiant stable fait qu'un second envoi met à jour la sortie au lieu de la dupliquer ;
        // la version croissante donne la priorité au dernier envoi.
        fun meta(part: String) = Metadata.activelyRecorded(
            device = Device(type = Device.TYPE_PHONE), clientRecordId = "halolibre-$id-$part",
            clientRecordVersion = version,
        )

        val step = maxOf(1, samples.size / MAX_POINTS + 1)
        val thinned = samples.filterIndexed { i, _ -> i % step == 0 || i == samples.lastIndex }

        val route = if (HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE in allowed) ExerciseRoute(
            thinned.map {
                ExerciseRoute.Location(
                    time = Instant.ofEpochMilli(it.fix.time), latitude = it.fix.lat, longitude = it.fix.lon,
                    horizontalAccuracy = Length.meters(it.fix.accuracy), altitude = it.fix.ele?.let(Length::meters),
                )
            },
        ) else null

        val records = mutableListOf<Record>(
            ExerciseSessionRecord(
                startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_BIKING, title = tr("Sortie vélo", "Bike ride"),
                metadata = meta("seance"), exerciseRoute = route,
            ),
        )
        if (may(DistanceRecord::class)) records += DistanceRecord(
            startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
            distance = Length.meters(ride.stats.distance), metadata = meta("distance"),
        )
        if (may(SpeedRecord::class)) records += SpeedRecord(
            startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
            samples = thinned.map { SpeedRecord.Sample(Instant.ofEpochMilli(it.fix.time), Velocity.metersPerSecond(it.speed)) },
            metadata = meta("vitesse"),
        )
        val climb = elevationGain(samples)
        if (climb > 0 && may(ElevationGainedRecord::class)) records += ElevationGainedRecord(
            startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
            elevation = Length.meters(climb), metadata = meta("denivele"),
        )
        val kcal = estimateKcal(ride.stats, weightKg.toDouble())
        if (kcal != null && may(TotalCaloriesBurnedRecord::class)) records += TotalCaloriesBurnedRecord(
            startTime = start, startZoneOffset = startOffset, endTime = end, endZoneOffset = endOffset,
            energy = Energy.kilocalories(kcal), metadata = meta("calories"),
        )
        return records
    }

    companion object {
        private const val MAX_POINTS = 3000

        val PERMISSIONS: Set<String> = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class),
            HealthPermission.getWritePermission(SpeedRecord::class),
            HealthPermission.getWritePermission(ElevationGainedRecord::class),
            HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class),
            HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE,
        )
    }
}
