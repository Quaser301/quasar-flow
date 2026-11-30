package com.example.campbnb

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.example.campbnb.ui.theme.CampBnbTheme
import com.example.campbnb.notifications.NotificationChannels
import com.example.campbnb.notifications.NotificationRoutes
import com.example.campbnb.notifications.NotificationWatcher
import com.example.campbnb.notifications.SystemNotifier
import com.example.campbnb.models.codeTextOfOpenedLink
import com.example.campbnb.models.qrPayloadExtraKey
import com.example.campbnb.models.qrScreenOfLinkPayload
import com.example.campbnb.notifications.ConfirmationCsvDelivery

class MainActivity : ComponentActivity() {
    private val watcher by lazy {
        NotificationWatcher(
            AppContainer.notificationController,
            SystemNotifier(applicationContext),
            // Confirmation auto-download for entrants who chose CSV.
            ConfirmationCsvDelivery(
                AppContainer.notificationPreferencesService,
                AppContainer.reservationRepository,
                AppContainer.campsiteRepository,
                AppContainer.fileDownloadWriter,
                onSaved = { fileName, cancelled ->
                    // The listener may call back off the main thread, so hop to it.
                    runOnUiThread {
                        val event = if (cancelled) "Reservation cancelled" else "Reservation confirmed"
                        Toast.makeText(
                            applicationContext,
                            "$event. Saved $fileName to your Downloads folder",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
        )
    }

    // Names this app's one permission ask, so the answer the device sends back is
    // matched to the ask it belongs to.
    private val cameraAnswerId = 1

    // The device answers with one result per permission it was asked about, and this
    // is the value that means the user allowed it (PERMISSION_GRANTED is 0, not 1).
    private val permissionAllowed = PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // channels must exist before any notifications are posted
        NotificationChannels.createAll(applicationContext)

        // run Dependency INIT
        AppContainer.init(applicationContext)

        if (savedInstanceState == null) {
            handleNotificationIntent(intent)
            handleQrLinkIntent(intent)

            // Nothing else moves a reservation from PENDING to ACTIVE when its start
            // date arrives, and the owner's Active and Past tabs read ACTIVE ones. A
            // failed run is simply retried on the next launch.
            AppContainer.reservationRepository.activateDueReservations { }
        }

        // The scanner screen needs the device's camera, and only this app can ask the
        // device to let it be used: the ask belongs to the activity the app runs on,
        // not to a screen. It is asked once, at start, and only a NO is carried as a
        // fact the scanner reads, so the screen opens its camera unless the device
        // says no. A device that shows no dialog and never calls back keeps its
        // camera, and the camera's own failure is what the screen then reports.
        requestPermissions(arrayOf(android.Manifest.permission.CAMERA), cameraAnswerId)

        setContent {
            CampBnbTheme {
                LaunchedEffect(AppContainer.deviceID) {
                    watcher.start(AppContainer.deviceID)
                }
                CampBnbApp(
                    deps = AppContainer
                )
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
        handleQrLinkIntent(intent)
    }

    /** The answer to the camera ask above: the device calls back with what the user
     * chose, and the app carries only a NO as a fact the scanner reads. A device
     * that never calls back leaves the fact false, so its camera is still opened. */
    @Deprecated("This method has been deprecated in favor of using the Activity Result API\n      which brings increased type safety via an {@link ActivityResultContract} and the prebuilt\n      contracts for common intents available in\n      {@link androidx.activity.result.contract.ActivityResultContracts}, provides hooks for\n      testing, and allow receiving results in separate, testable classes independent from your\n      activity. Use\n      {@link #registerForActivityResult(ActivityResultContract, ActivityResultCallback)} passing\n      in a {@link RequestMultiplePermissions} object for the {@link ActivityResultContract} and\n      handling the result in the {@link ActivityResultCallback#onActivityResult(Object) callback}.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == cameraAnswerId) {
            AppContainer.cameraRefused = grantResults.any { outcome ->
                outcome != permissionAllowed
            }
        }
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return

        val route = intent.getStringExtra(
            NotificationRoutes.EXTRA_ROUTE
        ) ?: return

        val notificationId = intent.getStringExtra(
            NotificationRoutes.EXTRA_NOTIFICATION_ID
        )

        if (!notificationId.isNullOrBlank()) {
            AppContainer.notificationController.markRead(notificationId)
        }
        // Open the screen the notification points to: the Intent's route text is
        // written by SystemNotifier and decodes back to a typed Screen route here,
        // so the app graph navigates a real screen and a renamed screen breaks
        // decode at compile time instead of opening a dead string route.
        val screen = NotificationRoutes.screenFromIntentText(route)
        if (screen != null) {
            AppContainer.pendingScreen = screen
        }
    }

    /** A CampBNB code opened by the device's own camera arrives with the code's text in
     * the [qrPayloadExtraKey] extra, or — now that the manifest registers the code's
     * own scheme — as the opened URI itself, which is read back into code text first:
     * resolve it into the route to open (the campsite the code names while it still
     * works, the old-code notice when it is dead). The sign-in above has already run,
     * so the user's data populates before the first screen renders (US 01.05.02). */
    private fun handleQrLinkIntent(intent: Intent?) {
        if (intent == null) return

        val opened = intent.getStringExtra(qrPayloadExtraKey) ?: intent.data?.toString() ?: return

        val codeText = codeTextOfOpenedLink(opened) ?: return
        val screen = qrScreenOfLinkPayload(codeText)
        if (screen != null) {
            AppContainer.pendingScreen = screen
        }
    }

    override fun onDestroy() {
        watcher.stop()
        super.onDestroy()
    }
}