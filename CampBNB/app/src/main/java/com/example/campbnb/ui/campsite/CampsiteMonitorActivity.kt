package com.example.campbnb.ui.campsite

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.campbnb.controller.CampsiteController
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.CampsiteModel
import com.example.campbnb.models.ViewObserver
import com.example.campbnb.ui.shared.AppViewModificationIsValidForCurrentWindowChecker
import com.example.campbnb.ui.shared.observeModel
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSetting
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.data.NoFileDownloadWriter
import com.example.campbnb.data.FileDownloadWriter
import com.example.campbnb.models.QRCode
import com.example.campbnb.models.qrImageFileBytes
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.campbnb.R
import com.example.campbnb.notifications.NotificationChannels
import com.example.campbnb.notifications.NotificationPermission
// Prompted Claude Sonnet 5.5 to build this screen the same way as LotteryMonitorActivity,
// but listing the owner's campsites (US 02.03.01).

/**
 * View: the owner's "My Campsites" list. Same layout as the owner's lottery list: a Back
 * button and title at the top, one card per campsite the owner registered, and a wide
 * "Register Campsite" button at the bottom.
 *
 * Functions:
 * - update: required by ViewObserver, nothing to do
 * - CampsiteMonitor: the screen
 *
 * @property goHome Called if the app view changes to one that cannot show this screen.
 * @property goBack Called when the Back button is tapped.
 * @property goToRegisterCampsite Called when the Register Campsite button is tapped.
 * @property goToCampsiteDetails Called with the campsite when its Details button is tapped.
 * @property goToEditCampsite Called with the campsite when its Edit button is tapped.
 * @property fileDownloadWriter The shared download-system provider that writes a campsite's
 *   QR code file; a screen without one keeps the button inert-safe through the default.
 * @property appViewSettings The live app view setting.
 * @property deviceID The device id, used as the owner id when none is given.
 * @property campsiteRepository The shared campsite boundary; the screen reads every
 *   campsite through it, so it never builds its own.
 */
class CampsiteMonitorActivity(
    val goHome: () -> Unit,
    val goBack: () -> Unit,
    val goToRegisterCampsite: () -> Unit,
    val goToCampsiteDetails: (Campsite) -> Unit,
    val goToEditCampsite: (Campsite) -> Unit,
    val fileDownloadWriter: FileDownloadWriter = NoFileDownloadWriter(),
    val appViewSettings: AppViewSetting,
    val deviceID: String,
    val campsiteRepository: CampsiteRepository
) : ViewObserver<CampsiteModel> {

    // Required by ViewObserver. The screen redraws through observeModel(), so there is
    // nothing to do here.
    override fun update(model: CampsiteModel) {}

    // List of the owner's campsites
    @Composable
    fun CampsiteMonitor(
        model: CampsiteModel,
        controller: CampsiteController,
        ownerId: String = ""
    ) {
        observeModel(model)
        // The device context, so a saved file can raise a real notification.
        val deviceContext = LocalContext.current
        var campsiteToDelete by remember {
            mutableStateOf<Campsite?>(null)
        }

        var deleteError by remember {
            mutableStateOf("")
        }

        var qrDownloadError by remember {
            mutableStateOf("")
        }

        val repository = campsiteRepository
        AppViewModificationIsValidForCurrentWindowChecker(
            goHome,
            appViewSettings,
            listOf(
                AppView.EntrantView,
                AppView.AdminView
            )
        )

        // Must be the same id registerCampsite() saves as the owner, which is the device id.
        val resolvedOwnerId = ownerId.ifBlank { deviceID }

        LaunchedEffect(resolvedOwnerId) {
            if (resolvedOwnerId.isNotBlank()) {
                controller.loadOwnerCampsites(resolvedOwnerId)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { goBack() },
                    modifier = Modifier.testTag("campsites_back").padding(8.dp)
                ) {
                    Text(
                        text = "Back",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Text(
                    text = "My Campsites",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Read the list here, outside the LazyColumn. CampsiteModel is not Compose state,
            // so LazyColumn only sees a new list if its content lambda captures the new list.
            val campsites = model.ownedCampsites
            if (deleteError.isNotEmpty()) {
                Text(
                text = deleteError,
                color = MaterialTheme.colorScheme.error)
            }
            if (qrDownloadError.isNotEmpty()) {
                Text(
                text = qrDownloadError,
                color = MaterialTheme.colorScheme.error)
            }
            // A list that could not be pulled says so; the words below describe an owner
            // who has nothing registered, not a read that failed.
            if (model.listReadFailure.isNotBlank()) {
                Text(
                text = model.listReadFailure,
                color = MaterialTheme.colorScheme.error)
            }

            if (campsites.isEmpty() && model.listReadFailure.isBlank()) {
                Text(
                    text = "You have not registered any campsites yet.",
                    modifier = Modifier.padding(16.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(campsites) { campsite ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = campsite.campName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = campsite.campLoc,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Price: $${campsite.campPrice}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Column(
                                modifier = Modifier.padding(start = 8.dp),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Button(
                                    modifier = Modifier.testTag("campsite_details_open"),
                                    onClick = { goToCampsiteDetails(campsite) }
                                ) {
                                    Text("Details")
                                }
                                Button(
                                    modifier = Modifier.testTag("campsite_edit_open"),
                                    onClick = { goToEditCampsite(campsite) }
                                ) {
                                    Text("Edit")
                                }
                                Button(
                                    modifier = Modifier.testTag("campsite_delete_mark"),
                                    onClick = {
                                    campsiteToDelete = campsite
                                }) {
                                    Text("Delete")
                                }
                                // A code for this campsite, keeping working forever (the
                                // reserved default), written through the download system.
                                Button(
                                    modifier = Modifier.testTag("campsite_code_download"),
                                    onClick = {
                                    val code = QRCode(campsiteId = campsite.id)
                                    fileDownloadWriter.downloadFile(
                                        code.fileName(),
                                        qrImageFileBytes(code)
                                    ) { result ->
                                        if (result.isSuccess) {
                                            qrDownloadError = ""
                                            // The saved file is announced on the device
                                            // itself, so the owner hears about it without
                                            // watching the screen.
                                            notifySavedCode(deviceContext, code.fileName())
                                        } else {
                                            qrDownloadError = "Could not save ${campsite.campName}'s QR code file"
                                        }
                                    }
                                }) {
                                    Text("Download QR Code File")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Wide, short rectangular button at the bottom
            Button(
                onClick = { goToRegisterCampsite() },
                modifier = Modifier
                    .testTag("register_campsite")
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Register Campsite",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(16.dp))
        }
        if (campsiteToDelete != null) {
            val site = campsiteToDelete!!
            AlertDialog(
                onDismissRequest = {
                    campsiteToDelete = null
                },
                title = { Text("Delete Campsite") },
                text = { Text("Are you sure you want to delete ${site.campName}?") },
                confirmButton = {
                    TextButton(
                        modifier = Modifier.testTag("campsite_delete_confirm"),
                        onClick = {
                            repository.deleteCampsite(site.id) { result ->
                                if (result.isSuccess) {
                                    controller.loadOwnerCampsites(resolvedOwnerId)
                                    campsiteToDelete = null
                                } else {
                                    deleteError = "Could not delete campsite"
                                }
                            }
                        }
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(
                        modifier = Modifier.testTag("campsite_delete_cancel"),
                        onClick = {
                            campsiteToDelete = null
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
/**
 * Raises a real device notification for a saved QR code file, on the app's general
 * channel. The file itself is the record; this only tells the owner it is there,
 * so the notice carries no route back into the app.
 */
private fun notifySavedCode(context: android.content.Context, fileName: String) {
    if (!NotificationPermission.isGranted(context)) return

    val banner = NotificationCompat.Builder(context, NotificationChannels.GENERAL)
        .setSmallIcon(R.drawable.ic_stat_campsite)
        .setContentTitle("QR code saved")
        .setContentText("Saved $fileName to your Downloads folder")
        .setAutoCancel(true)
        .build()
    NotificationManagerCompat.from(context).notify(fileName.hashCode(), banner)
}
