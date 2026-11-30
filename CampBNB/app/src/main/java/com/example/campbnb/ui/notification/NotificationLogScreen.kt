package com.example.campbnb.ui.notification

// AI-assisted (re-pull of US 03.08.01, debug screen): written by Qwen 3.8 Flash Next Coder
// IQ1_M.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.campbnb.data.NotificationRepository
import com.example.campbnb.models.LogLineStyle
import com.example.campbnb.models.NotificationLogLine
import com.example.campbnb.models.UserModel
import com.example.campbnb.models.ViewObserver
import com.example.campbnb.ui.components.BackArrow
import com.example.campbnb.ui.components.unresolvableProfileLabel
import com.example.campbnb.viewModels.LogViewState
import com.example.campbnb.viewModels.NotificationLogViewModel
import com.example.campbnb.ui.theme.FieldGrey
import com.example.campbnb.ui.screens.ExploreScreen
import com.example.campbnb.ui.shared.BarWithBackChevronAndHeaderCentered
import com.example.campbnb.ui.theme.DataColor
import com.example.campbnb.ui.theme.DataColorImportant
import com.example.campbnb.ui.theme.DataColorUseful
import com.example.campbnb.ui.theme.AdminInfoColor
import com.example.campbnb.ui.theme.AdminInteractionColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import com.example.campbnb.ui.theme.ButtonEnd
import com.example.campbnb.ui.theme.ButtonGradient
import com.example.campbnb.ui.theme.DeleteStart
import androidx.compose.ui.graphics.Brush

// Soft green page behind the cards, and the dark green band across the top of each card.
private val PageBackground = Brush.verticalGradient(listOf(Color(0xFFF1F8E8), Color(0xFFD9EBC6)))
private val CardHeader = Brush.horizontalGradient(listOf(Color(0xFF588157), Color(0xFF6A994E)))
/**
 * A notification log body: a header, a button that reads the log again, and the log itself
 * below them.
 *
 * The header names the log and the caller hands the repository to read, so one composable
 * draws every view that lists notifications: the whole-collection debug log and an owner's
 * own sent notices are the same drawing with a different title and a different repository.
 * Which notices a view may list is decided by whoever hands over that repository - the app
 * graph hands the plain one where a view may see everything, and the scoped one where a
 * viewer may list only their own. Nothing here knows about roles or permissions.
 *
 * The screen only draws. What the log holds and the lines it shows come from
 * [NotificationLogViewModel], which reads whatever that repository serves once when the log
 * opens and turns it into lines; the screen never reaches the records themselves and does no
 * formatting of its own. Opening a dropdown is a tap on its bar: the view adds that entry's
 * receivers and its notice to the lines, and the keyed list draws only the lines that differ.
 *
 * Registration is done separately: this composable is only the body.
 *
 * @param title The header text naming this log.
 * @param notificationSource Where the notices this view may list are read from.
 * @param returnFunc The return function used by the back button. Not passing one leaves the
 * header without a back control, which is how a view set inside another screen gets its
 * title while that screen owns going back. Passing the direct Nav reference is not done,
 * since the current navigation method (from the [ExploreScreen]) would then return to the
 * sign-in page.
 * @param profileText How a profile reference is drawn. The default is the stable resolver for
 *     listings that cannot look up saved users, so it labels unknown references as such. A
 *     caller that can resolve references hands this its own stable lookup.
 * @param savedUsers The saved-user model the log watches, so a late arrival of profiles
 *     re-resolves the receiver lines of what was already read. The default is a private model
 *     nothing ever notifies, which resolves only at the read time.
 * @param rawIdsAllowed Whether this viewer may read the raw database key an entry is looked
 *     up by. Only the admin's own debug view may; a viewer listing their own correspondence
 *     gets bars that end at where the notice opens.
 * @param showOpens Whether this viewer may see where a notice opens. Only the admin's own
 *     debug view names that: an owner listing the notices they sent has no use for where
 *     their own notice opens on the other end, so their bars end at the notice's time.
 * @param deleteNotice Asked with the database key of the entry a bar names, when this viewer
 *     may remove their own notices, and with what to run once the store confirms the removal.
 *     A confirmed removal drops the entry from what is drawn, so the entry stops showing
 *     without the viewer tapping Refresh. Passing nothing leaves the entries without a
 *     delete control.
 */
@Composable
fun NotificationLogScreen(
    title: String,
    notificationSource: NotificationRepository,
    returnFunc: (() -> Unit)? = null,
    profileText: (String) -> String = unresolvableProfileLabel,
    savedUsers: UserModel = UserModel(),
    // Only the admin's own debug view may read the raw database keys an entry is looked
    // up by; a viewer listing their own correspondence may not.
    rawIdsAllowed: Boolean = true,
    // Nor may it see where a notice they sent opens on the other end.
    showOpens: Boolean = true,
    // Asked with the database key of the entry a bar names, when this viewer may remove
    // their own notices. The action reports back whether the store confirmed the removal.
    deleteNotice: ((String, (removed: Boolean) -> Unit) -> Unit)? = null,
) {
    val display = viewModel {
        NotificationLogViewModel(
            source = notificationSource,
            showDbIds = rawIdsAllowed,
            showOpens = showOpens,
            profileLabel = profileText
        )
    }
    val state by display.state.collectAsState()

    // Profiles arriving after this log opened re-name the receivers already drawn: the view
    // model keeps the entries, so only the lines are derived again.
    DisposableEffect(savedUsers) {
        val profileWatcher = object : ViewObserver<UserModel> {
            override fun update(changedUsers: UserModel) {
                display.reflowLines()
            }
        }
        savedUsers.addView(profileWatcher)
        onDispose {
            savedUsers.removeView(profileWatcher)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBackground)
            .padding(top = 32.dp, start = 16.dp, end = 16.dp)
    ) {
        if (returnFunc == null) {
            Text(
                title,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            BarWithBackChevronAndHeaderCentered(returnFunc, title)
        }
        Spacer(Modifier.height(4.dp))
        // Green pill, like the app's other buttons.
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(50))
                .background(ButtonGradient)
                .testTag("log_refresh")
                .clickable(onClick = {
                    display.readLog()
                })
                .padding(horizontal = 28.dp, vertical = 8.dp)
        ) {
            Text(
                "Refresh",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }
        Spacer(Modifier.height(12.dp))
        when (val shown = state) {
            is LogViewState.Loading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = ButtonEnd,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Reading Notifications...", fontSize = 18.sp, color = AdminInfoColor)
                }
            }

            is LogViewState.Error -> {
                Text(shown.message, fontSize = 18.sp, color = AdminInfoColor)
            }

            is LogViewState.Ready -> {
                if (shown.lines.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No logs to show!", fontSize = 22.sp, color = AdminInfoColor)
                    }
                } else {
                    // The lines arrive flat; group them by entry so each entry is one card.
                    val entries = remember(shown.lines) {
                        shown.lines.groupBy { it.logId }.values.toList()
                    }
                    Text(
                        if (entries.size == 1) "1 notification" else "${entries.size} notifications",
                        fontSize = 13.sp,
                        color = AdminInfoColor,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(items = entries, key = { it.first().lineKey }) { entryLines ->
                            NotificationLogEntryCard(display, entryLines, deleteNotice)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Draws one log entry as a single white card: the dropdown bar on top, its receivers and
 * notice below once it is open, and the delete control at the bottom when the viewer may
 * remove their own notices.
 *
 * @param display The holder of the dropdown expansion state, so the bar can open its entry.
 * @param entryLines Every line of one entry: its dropdown bar, then its details if open.
 * @param deleteNotice Asked with the database key of the entry when the viewer may remove
 *     their own notices, and with what to run once the store confirms it; nothing passed
 *     means the entry has no delete control.
 */
@Composable
private fun NotificationLogEntryCard(
    display: NotificationLogViewModel,
    entryLines: List<NotificationLogLine>,
    deleteNotice: ((String, (removed: Boolean) -> Unit) -> Unit)? = null,
) {
    val bar = entryLines.firstOrNull { it.style == LogLineStyle.DROPDOWN } ?: return
    val details = entryLines.filter { it.style != LogLineStyle.DROPDOWN }
    val isOpen = details.isNotEmpty()
    val remove = deleteNotice
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .shadow(3.dp, shape)
            .clip(shape)
            .background(Color.White)
    ) {
        // Green header band: tapping it opens or closes the entry.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("log_dropdown")
                .clickable(onClick = {
                    display.toggleLog(bar.logId)
                })
                .background(CardHeader)
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                bar.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (isOpen) "Collapse" else "Expand",
                tint = Color.White
            )
        }

        // The white part only exists when there is something to put in it.
        if (isOpen || remove != null) {
            Column(modifier = Modifier.padding(14.dp)) {
                details.forEach { line -> NotificationLogDetail(line) }

                if (remove != null) {
                    if (isOpen) Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            val entryId = display.entryIdFor(bar.logId)
                            if (entryId.isNotEmpty()) {
                                // The entry is dropped from what this view holds only once
                                // the store confirms the removal, so the list does not
                                // re-read and jump back to its top.
                                remove(entryId) { removed ->
                                    if (removed) {
                                        display.dropEntry(bar.logId)
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .testTag("log_delete")
                            .align(Alignment.End)
                            .height(34.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DeleteStart,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
                    ) {
                        Text("Delete", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** One detail of an open entry: a small caps label over its value. */
@Composable
private fun NotificationLogDetail(line: NotificationLogLine) {
    val label = when (line.style) {
        LogLineStyle.RECIPIENT -> "Recipients"
        LogLineStyle.NOTICE_TITLE -> "Title"
        LogLineStyle.NOTICE_BODY -> "Body"
        LogLineStyle.DROPDOWN -> return
    }
    val isTitle = line.style == LogLineStyle.NOTICE_TITLE

    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            label.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            color = ButtonEnd
        )
        Text(
            line.text,
            fontSize = if (isTitle) 16.sp else 14.sp,
            fontWeight = if (isTitle) FontWeight.SemiBold else FontWeight.Normal,
            color = if (line.style == LogLineStyle.NOTICE_BODY) AdminInfoColor else DataColor
        )
    }
}
