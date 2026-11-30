package com.example.campbnb.notifications

import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.data.FileDownloadWriter
import com.example.campbnb.data.NotificationPreferencesService
import com.example.campbnb.data.ReservationRepository
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.Notification
import com.example.campbnb.models.NotificationSettings
import com.example.campbnb.models.NotificationType
import com.example.campbnb.models.ReservationModel
import com.example.campbnb.models.cancellationCsvBytesOf
import com.example.campbnb.models.cancellationCsvFileName
import com.example.campbnb.models.reservationCsvBytesOf
import com.example.campbnb.models.reservationCsvFileName

/**
 * Delivers a reservation confirmation (US 01.05.02) or cancellation (US 01.07.02) as an
 * auto-downloaded CSV instead of a banner, for entrants whose Confirmation Settings choice
 * is CSV.
 */
class ConfirmationCsvDelivery (
    private val preferences: NotificationPreferencesService,
    private val reservations: ReservationRepository,
    private val campsites: CampsiteRepository,
    private val writer: FileDownloadWriter,
    // Called with the file name when a CSV was saved, and whether it is a cancellation
    // receipt, so the app can tell the user.
    private val onSaved: (fileName: String, cancelled: Boolean) -> Unit = { _, _ -> }
) {
    /** True when this user chose CSV in Confirmation Settings. */
    fun wantsCsv(userId: String): Boolean =
        NotificationSettings.CSV in preferences.notificationSettingsFor(userId)

    /**
     * Writes the CSV for the reservation the notification names: a confirmation file for a
     * confirmation, a cancellation receipt for a cancellation.
     *
     * @param onResult true if the file was written; false when it was not (not this user's
     * own reservation, a failed lookup or a failed write), so the caller can fall back.
     */
    fun deliver(notification: Notification, userId: String, onResult: (Boolean) -> Unit) {
        if (notification.reservationId.isBlank()) {
            onResult(false)
            return
        }
        val cancelled = notification.type == NotificationType.CANCELLATION
        reservations.getByLotteryEntry(
            notification.reservationId,
            { reservation ->
                // The owner is told of the same event; only the entrant gets the CSV.
                if (reservation == null || reservation.entrantId != userId) {
                    onResult(false)
                } else {
                    campsites.getById(
                        reservation.campsiteId,
                        { campsite -> write(reservation, campsite, cancelled, onResult) },
                        { _ -> write(reservation, null, cancelled, onResult) } // still write, with the id as location
                    )
                }
            },
            { _ -> onResult(false) }
        )
    }

    private fun write(
        reservation: ReservationModel,
        campsite: Campsite?,
        cancelled: Boolean,
        onResult: (Boolean) -> Unit
    ) {
        val fileName =
            if (cancelled) cancellationCsvFileName(reservation)
            else reservationCsvFileName(reservation)
        val bytes =
            if (cancelled) cancellationCsvBytesOf(reservation, campsite)
            else reservationCsvBytesOf(reservation, campsite)

        writer.downloadFile(fileName, bytes) { result ->
            if (result.isSuccess) onSaved(fileName, cancelled)
            onResult(result.isSuccess)
        }
    }
}
