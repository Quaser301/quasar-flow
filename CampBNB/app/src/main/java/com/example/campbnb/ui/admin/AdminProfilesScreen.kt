package com.example.campbnb.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.campbnb.ui.shared.observeModel
import com.example.campbnb.ui.theme.ButtonEnd
import com.example.campbnb.ui.theme.ButtonStart
import com.example.campbnb.models.Role
import com.example.campbnb.models.User
import com.example.campbnb.models.UserModel
import com.example.campbnb.controller.AdminController
import com.example.campbnb.ui.components.BackArrow
import com.example.campbnb.ui.components.GradientButton
import com.example.campbnb.ui.theme.DeleteGradient
import com.example.campbnb.ui.theme.ButtonGradient
import com.example.campbnb.ui.shared.BarWithBackChevronAndHeaderCentered
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import com.example.campbnb.models.ImageKind
import com.example.campbnb.ui.shared.StoredImage

// Soft green behind the role pill; the same green the Explore map placeholder uses.
private val SoftGreen = Color(0xFFE3EFD9)

/**
 * One browsed profile row: the three fields the admin sees, each already turned
 * into its display label. Not an Identifiable: this is a view over the saved
 * users, nothing here is written to the database.
 *
 * @property nameLabel The display name, or a placeholder when none was given.
 * @property emailLabel The email address, or a placeholder when none was given.
 * @property rolesLabel The held roles separated by slashes, or a placeholder
 * when none are held.
 * @property userId The id of the saved user this row stands for; the admin's actions on
 * the row (such as deleting the profile) are addressed to it.
 * @property isAdmin True if this user is an admin; admin profiles cannot be deleted, so
 * their settings do not offer the Delete Profile button.
 * @property isAdmin True if this user is an admin; admin profiles cannot be deleted, so
 * their settings do not offer the Delete Profile button.
 * @property profileImg The user's profile picture as stored text; empty if none. The admin
 * can click it to remove it (US 03.03.01).
 * @property isOwner True if this user holds the OWNER role; owners get the extra "Remove
 * Profile for App Policy Violation" setting (US 03.07.01).
 */
class ProfileRow(
    val nameLabel: String,
    val emailLabel: String,
    val rolesLabel: String,
    val userId: String = "",
    val isAdmin: Boolean = false,
    val profileImg: String = "",
    val isOwner: Boolean = false
) {}

/**
 * The order a browsed profile takes: the display name lowercased, so listing
 * order never depends on capitalization; users with no name sort last behind a
 * trailing marker no name carries. PLACEHOLDER NOTE: the request does not say
 * how rows must be ordered; this deterministic name-first order is the choice
 * made here.
 *
 * @param user One saved user.
 * @return The sort key its row takes.
 */
private fun profileSortKeyOf(user: User): String {
    val name = user.name.trim()
    if (name.isEmpty()) {
        return "zz~" + user.email
    }
    return name.lowercase()
}

/**
 * The display name of a saved user, with a placeholder when none was given.
 *
 * @param user One saved user.
 * @return The name label.
 */
private fun nameLabelOf(user: User): String {
    val name = user.name.trim()
    if (name.isEmpty()) {
        return "(no name)"
    }
    return name
}

/**
 * The email of a saved user, with a placeholder when none was given.
 *
 * @param user One saved user.
 * @return The email label.
 */
private fun emailLabelOf(user: User): String {
    if (user.email.isEmpty()) {
        return "(no email)"
    }
    return user.email.trim()
}

/**
 * The held roles of a saved user, separated by slashes, with a placeholder
 * when none are held.
 *
 * @param user One saved user.
 * @return The roles label.
 */
private fun roleLabelOf(user: User): String {
    if (user.roles.isEmpty()) {
        return "(no role)"
    }
    var label = ""
    for (role in user.roles) {
        if (label.isEmpty()) {
            label = role.name
        } else {
            label = label.plus("/") + role.name
        }
    }
    return label
}

/**
 * The browsed profile rows, from the saved users: one row per user, ordered by
 * their display name, each carrying exactly the three fields the admin browses.
 *
 * @param users The saved users.
 * @return One row per user; no users means no rows.
 */
fun profileRowsFor(users: List<User>): List<ProfileRow> =
    users.sortedBy { user -> profileSortKeyOf(user) }
        .map { user -> ProfileRow(nameLabelOf(user), emailLabelOf(user), roleLabelOf(user), user.id, user.hasRole(Role.ADMIN), user.profileImg, user.hasRole(Role.OWNER)) }

/**
 * The one-line text of a browsed profile row: name, email and roles, in the
 * order the admin reads them.
 *
 * @param row The row to describe.
 * @return The line the screen draws.
 */
fun profileRowText(row: ProfileRow): String =
    "${row.nameLabel}  -  ${row.emailLabel}  -  ${row.rolesLabel}"

/**
 * The Profiles subview: a back button in the top left, a Profiles header in the
 * top center, and every saved user as a browsed row under a scroll, so the
 * list keeps its order while the admin scrolls through it.
 *
 * Each row has a settings icon. Tapping it opens that row's admin settings, which hold a
 * red "Delete Profile" button (US 03.02.01). That button opens a confirmation pop-up
 * with an optional reason; confirming asks the [AdminController] to delete the profile.
 *
 * The screen redraws whenever the user model reports a new list, using the
 * shared observe helper; the caller passes that model and the controller keeps
 * filling it.
 *
 * @param back Called when the back button is pressed, so the admin returns to
 * the screen just on.
 * @param userModel The user model whose current list is browsed.
 * @param adminController Carries out the deletion the admin confirms.
 */
@Composable
fun AdminProfilesScreen(back: () -> Unit, userModel: UserModel, adminController: AdminController) {
    observeModel(userModel)
    // The rows are derived from the user list once per list, not once per frame: the
    // sort and the per-profile mapping were the profile screen's whole per-frame cost.
    val rows = remember(userModel.allUsers) {
        profileRowsFor(userModel.allUsers)
    }
    var openRowId by remember { mutableStateOf("") }
    var rowToDelete by remember { mutableStateOf<ProfileRow?>(null) }
    var ownerToRemove by remember { mutableStateOf<ProfileRow?>(null) }
    var rowToPromote by remember { mutableStateOf<ProfileRow?>(null) }
    var imageRow by remember { mutableStateOf<ProfileRow?>(null) }
    var notice by remember { mutableStateOf("") }

    Column {
        BarWithBackChevronAndHeaderCentered(back, "Profiles")
        if (notice.isNotBlank()) {
            Text(
                notice,
                fontSize = 14.sp,
                modifier = Modifier
                    .testTag("profiles_message")
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Box(Modifier.verticalScroll(rememberScrollState())) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = spacedBy(12.dp)
            )
            {
                for (row in rows) {
                    ProfileEntry(
                        row = row,
                        settingsOpen = openRowId == row.userId,
                        onToggleSettings = {
                            if (openRowId == row.userId) {
                                openRowId = ""
                            } else {
                                openRowId = row.userId
                            }
                        },
                        onDelete = { rowToDelete = row },
                        onRemoveOwner = { ownerToRemove = row },
                        onMakeAdmin = { rowToPromote = row },
                        onImageClick = { imageRow = row }
                    )
                }
            }
        }
    }

    val imageTarget = imageRow
    if (imageTarget != null) {
        AdminImageRemoval(
            title = imageTarget.nameLabel,
            stored = imageTarget.profileImg,
            onRemove = { reason ->
                adminController.removeImage(ImageKind.PROFILE, imageTarget.userId, reason) { _, message ->
                    notice = message
                }
            },
            onDismiss = { imageRow = null }
        )
    }

    val target = rowToDelete
    if (target != null) {
        ConfirmRemovalDialog(
            title = "Delete this profile?",
            message = target.nameLabel + " and all of their data will be permanently deleted. " +
                    "This cannot be undone.",
            confirmLabel = "Delete",
            reasonRequired = false,
            onConfirm = { reason ->
                rowToDelete = null
                adminController.deleteProfile(target.userId, reason) { success, message ->
                    notice = message
                    if (success) {
                        openRowId = ""
                    }
                }
            },
            onDismiss = { rowToDelete = null }
        )
    }

    val promoteTarget = rowToPromote
    if (promoteTarget != null) {
        ConfirmRemovalDialog(
            title = "Make this profile an admin?",
            message = promoteTarget.nameLabel + " will become an admin and can then manage profiles, " +
                    "campsites and reviews. Their existing data is kept.",
            confirmLabel = "Make Admin",
            reasonRequired = false,
            showReason = false,
            onConfirm = {
                rowToPromote = null
                adminController.makeAdmin(promoteTarget.userId) { success, message ->
                    notice = message
                    if (success) {
                        openRowId = ""
                    }
                }
            },
            onDismiss = { rowToPromote = null }
        )
    }

    val ownerTarget = ownerToRemove
    if (ownerTarget != null) {
        ConfirmRemovalDialog(
            title = "Remove this campsite owner?",
            message = ownerTarget.nameLabel + " will be permanently deleted, along with their campsites " +
                    "and lotteries. Entrants with a lottery entry or reservation at their campsites " +
                    "will be told. This cannot be undone.",
            confirmLabel = "Remove",
            reasonRequired = true,
            onConfirm = { reason ->
                ownerToRemove = null
                adminController.removeOwner(ownerTarget.userId, reason) { success, message ->
                    notice = message
                    if (success) {
                        openRowId = ""
                    }
                }
            },
            onDismiss = { ownerToRemove = null }
        )
    }
}

/**
 * One profile card, styled like the campsite cards on Explore: a white rounded card with a
 * soft shadow, the profile picture (or a green initial circle when there is none) on the
 * left, then the name, the email and the roles, and the settings icon on the right.
 * Opening the settings shows the same buttons as before underneath.
 */
@Composable
private fun ProfileEntry(
    row: ProfileRow,
    settingsOpen: Boolean,
    onToggleSettings: () -> Unit,
    onDelete: () -> Unit,
    onRemoveOwner: () -> Unit,
    onMakeAdmin: () -> Unit,
    onImageClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = spacedBy(12.dp)
            ) {
                ProfilePicture(row, onImageClick)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = spacedBy(2.dp)
                ) {
                    Text(
                        text = row.nameLabel,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = row.emailLabel,
                        fontSize = 13.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    RolePill(row.rolesLabel)
                }

                Text(
                    "\u2699",
                    fontSize = 24.sp,
                    color = ButtonEnd,
                    modifier = Modifier
                        .testTag("settings_" + row.userId)
                        .clickable(onClick = onToggleSettings)
                        .padding(8.dp)
                )
            }
            if (settingsOpen) {
                if (row.isAdmin) {
                    Text(
                        "Admin profiles cannot be deleted",
                        fontSize = 14.sp,
                        color = Color.Gray,
                        modifier = Modifier.testTag("admin_not_deletable_" + row.userId)
                    )
                }
                else if (row.isOwner) {
                    GradientButton(
                        text = "Remove Owner Profile",
                        onClick = onRemoveOwner,
                        brush = DeleteGradient,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .testTag("remove_owner_" + row.userId)
                    )
                } else {
                    GradientButton(
                        text = "Delete Profile",
                        onClick = onDelete,
                        brush = DeleteGradient,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .testTag("delete_profile_" + row.userId)
                    )

                }
                if (!row.isAdmin) {
                    GradientButton(
                        text = "Make Admin",
                        onClick = onMakeAdmin,
                        brush = ButtonGradient,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .testTag("make_admin_" + row.userId)
                    )
                }
            }
        }
    }
}

/**
 * The round profile picture. Tapping a real picture opens the admin's image settings
 * (US 03.03.01). With no picture, a green circle with the name's first letter stands in,
 * the same placeholder look the campsite cards use.
 */
@Composable
private fun ProfilePicture(row: ProfileRow, onImageClick: () -> Unit) {
    if (row.profileImg.isNotBlank()) {
        StoredImage(
            stored = row.profileImg,
            contentDescription = row.nameLabel,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .testTag("profile_image_" + row.userId)
                .clickable(onClick = onImageClick),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(ButtonStart, ButtonEnd))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = row.nameLabel.take(1).uppercase(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

/** The held roles in a small soft-green pill, like the guest pill on a campsite photo. */
@Composable
private fun RolePill(label: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(SoftGreen)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = ButtonEnd,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}