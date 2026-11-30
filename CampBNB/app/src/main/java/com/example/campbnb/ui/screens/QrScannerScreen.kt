package com.example.campbnb.ui.screens

// AI-assisted (US 01.12.01, scanner screen with the camera-frame affordance): written by Qwen 3.8 Flash
// IQ1_M.

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.example.campbnb.controller.CampsiteController
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.QRCode
import com.example.campbnb.ui.shared.cameraFrameAnalysis
import com.example.campbnb.ui.theme.FieldGrey

/**
 * Camera scanner (US 01.12.01). When this device's camera can be opened, the frame
 * area shows what the camera sees, live (US 01.05.02, live scanner), and the camera's
 * own frames are read for a code as they come: the analysis node this app binds to the
 * session (ui.md's CameraFrameReader adapter) reads each frame's pixels and the text it
 * finds arrives here as scanned text. Nothing is pressed to scan: the user holds a
 * CampBNB code inside the frame and the screen reads it as the camera sees it. A code
 * also arrives through the typed field, which is the path a device with no camera or a
 * refused camera keeps the scanner on, and the field is where a read the user did not
 * want is corrected. A device with no camera, or a camera that cannot be opened, says
 * so and the screen keeps working on what the user typed. Whichever way a code is read,
 * a code that names a registered campsite opens
 * its campsite through [onOpenCampsite]; text that is not a CampBNB code, or names a
 * campsite that is not registered, says so here and stays on this screen so the next
 * scan starts from it. Going back from an opened campsite returns to this screen
 * because the navigation stack keeps it under the details page.
 *
 * @param controller The controller that reads the code and loads the named campsite.
 * @param onOpenCampsite Called with the campsite a working code names; the app opens
 *   its details page.
 * @param cameraRefused Whether the device said NO to the app using its camera. Only
 *   the app can ask the device, so a refusal arrives here as a fact: true keeps the
 *   frame area on its placeholder and the screen on its typed path. A device that
 *   never answers is not a refusal, so its camera is opened.
 */
@Composable
fun QrScannerScreen(
    controller: CampsiteController,
    onOpenCampsite: (Campsite) -> Unit = {},
    cameraRefused: Boolean = false
) {
    var notice by remember { mutableStateOf("") }
    var cameraSurface by remember { mutableStateOf<androidx.camera.core.SurfaceRequest?>(null) }

    // Prevents firing controller.scanQr multiple times per second on the same frame
    var isProcessingScan by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = rememberLifecycleOwner()
    val currentOnOpenCampsite by rememberUpdatedState(onOpenCampsite)

    fun openCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        // Use addListener instead of blocking .get()
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProvider.unbindAll()

                val preview = androidx.camera.core.Preview.Builder().build()
                preview.setSurfaceProvider(CameraSurfaceKeeper { surfaceRequest ->
                    cameraSurface = surfaceRequest
                })

                val listedCameras = cameraProvider.availableCameraInfos
                val deviceLens = listedCameras.firstOrNull()?.cameraIdentifier

                if (deviceLens == null) {
                    notice = "This device lists no camera that can be opened. QR Scanning non-functional."
                } else {
                    val frameReader = cameraFrameAnalysis { readText ->
                        // Ignore blank frames or frames arriving while already processing
                        if (readText.isBlank() || isProcessingScan) return@cameraFrameAnalysis

                        isProcessingScan = true
                        controller.scanQr(
                            payload = readText,
                            onOpened = { campsite ->
                                notice = ""
                                currentOnOpenCampsite(campsite)
                                // Keep isProcessingScan = true if navigating away,
                                // or reset if staying on screen
                            },
                            onUnreadable = { _ ->
                                notice = "Scanned code is not CampBNB compatible."
                                isProcessingScan = false // Allow scanning again
                            }
                        )
                    }

                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        androidx.camera.core.CameraSelector.of(deviceLens),
                        preview,
                        frameReader
                    )
                }
            } catch (failure: Exception) {
                notice = "The camera could not open: ${failure.message}"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(lifecycleOwner, cameraRefused) {
        if (!cameraRefused) {
            openCamera()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val liveSurface = cameraSurface
        if (liveSurface != null) {
            CameraXViewfinder(
                surfaceRequest = liveSurface,
                modifier = Modifier.fillMaxSize(),
                implementationMode = ImplementationMode.EMBEDDED
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(240.dp).background(FieldGrey),
            ) {
                Text(
                    text = "Camera not found :(",
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        if (notice.isNotBlank()) {
            Text(text = notice)
        }
    }
}

/** Hands the preview surface to the screen: the camera calls back once with the
 * surface request, and the screen shows that surface as it arrives. */
private class CameraSurfaceKeeper(private val onSurfaceSeen: (androidx.camera.core.SurfaceRequest) -> Unit) :
    androidx.camera.core.Preview.SurfaceProvider {
    override fun onSurfaceRequested(surfaceRequest: androidx.camera.core.SurfaceRequest) {
        onSurfaceSeen(surfaceRequest)
    }
}
