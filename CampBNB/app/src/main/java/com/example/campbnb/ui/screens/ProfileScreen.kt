package com.example.campbnb.ui.screens

import android.util.Patterns
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.sp
import com.example.campbnb.data.NoNotificationPreferencesService
import com.example.campbnb.data.NotificationPreferencesService
import com.example.campbnb.data.AppSettingsService
import com.example.campbnb.data.NoAppSettingsService
import com.example.campbnb.ui.settings.AppPolicyDialog
import com.example.campbnb.ui.settings.EntrantSettingsItems
import com.example.campbnb.ui.settings.SettingsDropdown
import com.example.campbnb.ui.settings.SettingsGroupId
import com.example.campbnb.ui.settings.ViewSwitchMenu
import com.example.campbnb.viewModels.AppViewSettingController
import com.example.campbnb.viewModels.EntrantSettingsController
import com.example.campbnb.viewModels.OwnerSettingsController
import com.example.campbnb.viewModels.SettingsDisplayController
import com.example.campbnb.ui.components.GradientBarButton
import com.example.campbnb.data.ImageRepository
import com.example.campbnb.models.User
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.shared.StoredImage
import com.example.campbnb.ui.shared.rememberImagePicker

private val CampGreen = Color(0xFF3B6D11)
private val CampGreenDark = Color(0xFF27500A)
private val CampGreenLight = Color(0xFFEAF3DE)
private val DeleteRed = Color(0xFFA32D2D)

private const val DELETE_PHRASE = "DELETE"

/**
 * Profile tab for campers (entrants), owners and admins. Lets the user edit their name, email
 * and phone number (US 01.05.02) and delete their profile (US 01.07.03). They can also add,
 * change or remove their profile image (US 01.08.02): the screen picks the picture and turns
 * it into text, then reports it through [onImageChanged].
 * The screen only validates and reports; saving and deleting are done by the caller.
 *
 * @param role Decides the role chip and whether the owner row is shown.
 * @param initialName Current name stored for the user.
 * @param initialEmail Current email stored for the user.
 * @param initialPhone Current phone number stored for the user.
 * @param onSave Called with the validated name, email and phone when "Save changes" is tapped.
 * @param onManageCampsites Owner only: opens the owner's campsite list.
 * @param onDeleteProfile Called once the user has typed the confirmation phrase and confirmed.
 * @param isSaving True while a save is in flight; taps are ignored and the button shows "Saving…".
 * @param isDeleting True while a delete is in flight; the dialog's confirm button is locked.
 * @param entrantSettings The signed-in camper's own setting values (camper only).
 * @param ownerSettings The signed-in owner's own setting values (owner only).
 * @param notificationPreferences The storage that keeps the chosen notification settings.
 * @param userIdForSettings The user the chosen settings are saved under.
 * @param viewSettings The app view switch, drawn here for an admin: the settings are all
 *     read from one place, so the switch is not left behind on a second screen.
 * @param appSettings The storage that keeps the chosen view between app lifetimes.
 * @param profileImage The user's profile image as stored text; empty if there is none. Shown
 * in the round avatar, over the initials.
 * @param onImageChanged Called with the new picture as stored text after the user adds or
 * changes it, or with an empty string after they remove it. The caller saves it.
 * @param notificationsEnabled False if the camper opted out of notifications (US 01.10.01).
 * @param onNotificationsEnabledChange Called with the new choice when the camper flips the
 * notifications switch. Null hides the switch.
 *
 * @author Zino
 */
@Composable
fun ProfileScreen(
    role: UserRole,
    initialName: String,
    initialEmail: String,
    initialPhone: String,
    onSave: (name: String, email: String, phone: String) -> Unit,
    onManageCampsites: () -> Unit,
    onDeleteProfile: () -> Unit,
    isSaving: Boolean = false,
    isDeleting: Boolean = false,
    entrantSettings: EntrantSettingsController = EntrantSettingsController(),
    ownerSettings: OwnerSettingsController = OwnerSettingsController(),
    notificationPreferences: NotificationPreferencesService = NoNotificationPreferencesService(),
    userIdForSettings: String = "",
    viewSettings: AppViewSettingController,
    appSettings: AppSettingsService = NoAppSettingsService(),
    profileImage: String = "",
    onImageChanged: (String) -> Unit = {},
    notificationsEnabled: Boolean = true,
    onNotificationsEnabledChange: ((Boolean) -> Unit)? = null
) {
    // The app view switch keeps its own expansion state, so the Profile view holds a
    // display controller of its own rather than sharing the Settings screen's.
    val settingsDisplay = remember { SettingsDisplayController() }
    val context = LocalContext.current
    var showPolicyDialog by remember { mutableStateOf(false) }
    var name by remember(initialName) { mutableStateOf(initialName) }
    var email by remember(initialEmail) { mutableStateOf(initialEmail) }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf("") }

    val pickImage = rememberImagePicker(
        maxEdge = ImageRepository.PROFILE_EDGE,
        onPicked = { text ->
            imageError = ""
            onImageChanged(text)
        },
        onFailed = {
            imageError = "That image could not be used. Please pick a different one."
        }
    )

    val initials = name.split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }

    val roleLabel = when (role) {
        UserRole.CAMPER -> "Camper"
        UserRole.OWNER -> "Owner"
        UserRole.ADMIN -> "Admin"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Profile", fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier.size(72.dp).clip(CircleShape).background(CampGreenLight),
            contentAlignment = Alignment.Center
        ) {
            Text(initials, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = CampGreenDark)
            // Drawn over the initials once decoded; draws nothing when there is no image.
            StoredImage(
                stored = profileImage,
                contentDescription = "Profile image",
                modifier = Modifier.fillMaxSize().testTag("profile_image"),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(name, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(
            roleLabel,
            fontSize = 12.sp,
            color = CampGreenDark,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(CampGreenLight)
                .padding(horizontal = 10.dp, vertical = 2.dp)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { pickImage() },
                modifier = Modifier.testTag("profile_image_change")
            ) {
                Text(if (profileImage.isEmpty()) "Add photo" else "Change photo", color = CampGreen)
            }
            if (profileImage.isNotEmpty()) {
                TextButton(
                    onClick = {
                        imageError = ""
                        onImageChanged("")
                    },
                    modifier = Modifier.testTag("profile_image_remove")
                ) {
                    Text("Remove photo", color = DeleteRed)
                }
            }
        }
        if (imageError.isNotEmpty()) {
            Text(imageError, fontSize = 12.sp, color = DeleteRed)
        }

        Spacer(Modifier.height(24.dp))
        Text(
            "Personal information",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it; nameError = null },
            label = { Text("Full name") },
            isError = nameError != null,
            supportingText = { nameError?.let { Text(it) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = email,
            onValueChange = { email = it; emailError = null },
            label = { Text("Email") },
            isError = emailError != null,
            supportingText = { emailError?.let { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { input ->
                // Only digits and + - ( ) . space can be typed; capped at 20 characters
                if (input.length <= 20 && input.all { it.isDigit() || it in "+-(). " }) {
                    phone = input
                    phoneError = null
                }
            },
            label = { Text("Phone number") },
            isError = phoneError != null,
            supportingText = { phoneError?.let { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (isSaving) return@Button

                nameError = if (name.isBlank()) "Enter your name" else null
                emailError =
                    if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) "Enter a valid email" else null
                phoneError = validatePhone(phone)

                if (nameError == null && emailError == null && phoneError == null) {
                    onSave(name.trim(), email.trim(), phone.trim())
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = CampGreen, contentColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(if (isSaving) "Saving…" else "Save changes")
        }

        // Everything the settings hold is read from this one view: the signed-in user's
        // own settings, the app view switch (only an admin may switch), and the app policy
        // every role reads. An admin holds no settings of their own, so what their own
        // settings section would hold is the switch instead.
        if (role == UserRole.OWNER) {
            // since this role has no settings currently, we don't render the "My Settings".
        }
        else if (role != UserRole.ADMIN) {
            Spacer(Modifier.height(16.dp))
            Text(
                "My settings",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            if (role == UserRole.CAMPER) {
                EntrantSettingsItems(settings = entrantSettings)
                val pendingDelivery by entrantSettings.pendingDelivery.collectAsStateWithLifecycle()

                // Update: disabled until a setting changes. Pressing it applies the change
                // at once and saves it in the background (US 01.05.02).
                Spacer(Modifier.height(8.dp))
                GradientBarButton(
                    text = "Update",
                    enabled = pendingDelivery != null,
                    onClick = {
                        val toSave = entrantSettings.commitPending()
                        notificationPreferences.setNotificationSettings(userIdForSettings, toSave) { result ->
                            if (result.isFailure) {
                                Toast.makeText(context, "Could not save settings", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_update").fillMaxWidth()
                )

                // Opting out of notifications (US 01.10.01).
                if (onNotificationsEnabledChange != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Receive notifications", fontSize = 16.sp)
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { onNotificationsEnabledChange(it) },
                            modifier = Modifier.testTag("notifications_switch")
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(16.dp))
            SettingsDropdown(settingsDisplay, SettingsGroupId.APP_VIEW_SWITCH) {
                ViewSwitchMenu(settingsDisplay, viewSettings, appSettings, userIdForSettings)
            }
        }

        Spacer(Modifier.height(16.dp))
        if (role == UserRole.OWNER) {
            ProfileRow("Manage my campsites", onManageCampsites)
        }

        Spacer(Modifier.height(16.dp))
        GradientBarButton(
            text = "App Policy",
            onClick = { showPolicyDialog = true },
            modifier = Modifier.fillMaxWidth()
        )
        if (showPolicyDialog) {
            AppPolicyDialog(onDismiss = { showPolicyDialog = false })
        }

        Spacer(Modifier.height(24.dp))
        TextButton(
            onClick = { showDeleteDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Delete my profile", color = DeleteRed)
        }
    }

    if (showDeleteDialog) {
        DeleteProfileDialog(
            role = role,
            isDeleting = isDeleting,
            onConfirm = onDeleteProfile,
            onDismiss = { if (!isDeleting) showDeleteDialog = false }
        )
    }
}

@Composable
private fun ProfileRow(label: String, onClick: () -> Unit) {
    HorizontalDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp)
        Text("›", fontSize = 18.sp, color = Color.Gray)
    }
}

/** What deleting a profile takes with it, one line each, as the confirmation dialog tells [role]. */
private fun deletionConsequencesFor(role: UserRole): List<String> {
    if (role == UserRole.OWNER) {
        return listOf(
            "Your profile, your campsites and your lotteries will be permanently removed.",
            "Reservations at your campsites will be cancelled, and everyone connected to them will be told.",
            "Your own ratings, waiting-list entries and upcoming reservations will be removed too."
        )
    }
    return listOf(
        "Your profile and your ratings will be permanently removed.",
        "You will be taken off every waiting list, and your upcoming reservations will be cancelled."
    )
}

@Composable
private fun DeleteProfileDialog(
    role: UserRole,
    isDeleting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var typed by remember { mutableStateOf("") }
    // Admin profiles cannot be deleted from the app, so there is nothing to confirm.
    val canDelete = role != UserRole.ADMIN

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete your profile?") },
        text = {
            Column {
                if (!canDelete) {
                    Text("Admin profiles can't be deleted from the app.")
                } else {
                    Text("This can't be undone.", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    for (line in deletionConsequencesFor(role)) {
                        Text("•  $line", fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Type $DELETE_PHRASE to confirm.", fontSize = 13.sp)
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                // case-sensitive match, like GitHub's repo deletion
                enabled = canDelete && typed == DELETE_PHRASE && !isDeleting
            ) {
                Text(if (isDeleting) "Deleting…" else "Delete", color = DeleteRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private val PHONE_ALLOWED = Regex("""^\+?[0-9 ()\-.]+$""")

/**
 * Checks a phone number typed by the user.
 *
 * Allows an optional leading +, digits, spaces, dashes, dots and parentheses,
 * and requires between 10 and 15 digits (15 is the international maximum).
 *
 * @return An error message to show under the field, or null if the number is valid.
 */
internal fun validatePhone(phone: String): String? {
    val trimmed = phone.trim()
    if (trimmed.isEmpty()) return "Enter your phone number"
    if (!PHONE_ALLOWED.matches(trimmed)) return "Use only digits, spaces, dashes, and parentheses"

    val digits = trimmed.count { it.isDigit() }
    return when {
        digits < 10 -> "Phone number is too short"
        digits > 15 -> "Phone number is too long"
        else -> null
    }
}