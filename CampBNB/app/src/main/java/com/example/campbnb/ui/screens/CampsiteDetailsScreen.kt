package com.example.campbnb.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.campbnb.Screen
import com.example.campbnb.ui.components.EyeGlyph
import com.example.campbnb.ui.components.GradientBarButton
import com.example.campbnb.ui.components.GradientButton
import com.example.campbnb.ui.components.StarGlyph
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.screens.RoleBottomBar
import com.example.campbnb.ui.screens.tabsFor
import com.example.campbnb.ui.shared.StoredImage
import com.example.campbnb.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt
import com.example.campbnb.models.RemovalReason
import com.example.campbnb.models.PolicyReason
import com.example.campbnb.models.policyReasonLabel
import com.example.campbnb.ui.admin.ConfirmRemovalDialog
import com.example.campbnb.ui.admin.AdminImageRemoval
import com.example.campbnb.models.MapPin
import com.example.campbnb.models.hasPin
import com.example.campbnb.ui.map.CampsiteMapScreen

// Prompted Claude Sonnet 5.5 for some implementations, especially related to image deletion
// functionality for admins

/** Everything the details screen shows about one campsite. */
data class CampsiteDetails(
    val id: String,
    val name: String,
    val rating: Double = 0.0,
    val reviewCount: Int = 0,
    // The listing's advertised tags and its amenities are DIFFERENT parts of the record and
    // are drawn as two sections: a person reading the page can tell what the site claims
    // from what it offers, and an admin can take either out.
    val tags: List<String> = emptyList(),
    val amenities: List<String> = emptyList(),
    val capacityGuests: Int = 0,
    val location: String = "",
    val description: String = "",
    val imageUrl: String = "",
    // Price per night in dollars (0.0 means the owner never set one).
    val price: Double = 0.0,
    // The owner's own words about cancelling a stay; empty if they wrote none.
    val cancellationPolicy: String = ""
)

/** Stand-in data until a controller supplies real campsite details. */
fun placeholderDetails(id: String) = CampsiteDetails(
    id = id,
    name = "Campsite 1",
    rating = 5.0,
    reviewCount = 0,
    tags = listOf("Fire pit", "Lakeside", "Parking", "Pet friendly", "Washrooms"),
    amenities = listOf("Fire pit", "Washrooms"),
    capacityGuests = 6,
    location = "123 Nowhereville",
    description = "Lorem ipsum dansum wopan gangnam style hello my name is its actually " +
            "couture doe at dat mean merchant. But if he said would yes would go. I would actually like to.",
    price = 65.0,
    cancellationPolicy = "Free cancellation up to 48 hours before your stay."
)

/** The price shown on the price card, such as "$65.00 / night", or a note if none was set. */
fun priceText(price: Double): String {
    if (price <= 0.0) {
        return "Price not listed"
    }
    return String.format(Locale.US, "\$%.2f / night", price)
}

// Soft green used behind the info cards and the tag chips.
private val CardTint = Color(0xFFF2F7EE)
private val BodyGrey = Color(0xFF4A4A4A)

// Card colours for the sections of the page.
private val CardBorder = Color(0xFFE3EBDD)
private val LotteryOpenTint = Color(0xFFE3F4DA)
private val LotteryClosedTint = Color(0xFFF1F1F1)
private val LotteryClosedPill = Color(0xFF9E9E9E)
private val RateTint = Color(0xFFFFF6DD)
private val RateBorder = Color(0xFFF6E3A8)

/** How many words a chip section shows before its "View all" button opens the rest. */
private const val SECTION_WORDS_SHOWN = 3

/**
 * Details page for one campsite, opened from an image in Explore or Search.
 *
 * The layout is the same for every role: a green header with the campsite's name, then a column
 * of cards: the rating, the price (with a button that opens the cancellation policy), the
 * capacity and location, the listing's tags and its amenities as two separate chip sections, and
 * the description. Campers also get two cards of their own: the lottery status (the content
 * passed in as [lotteryContent]) and the rating and review boxes (the content passed in as
 * [entrantContent]).
 *
 * The role's action sits in its own strip under the scrolling content, so nothing can slide
 * underneath it:
 *  - Camper: a "Lottery" bar that opens a menu with the join or leave action. It appears only
 *    when the campsite has an active lottery ([lotteryButtonEnabled]).
 *  - Owner: no action strip.
 *  - Admin: a red "Delete Site" button, which asks for confirmation and then for the app-policy
 *    reason (US 03.01.01), and a "Delete Attribute" bar that opens a menu of the listing's
 *    tags and amenities; choosing one deletes that one and asks for the policy it broke.
 *
 * The role's bottom bar stays visible, with Explore highlighted.
 *
 * @param role Decides the bottom bar and which action strip is shown.
 * @param campsite What to show.
 * @param onBack Called when the back circle is tapped.
 * @param onTabSelected Called with the Screen a bottom bar circle's tab shows when that
 *     circle is tapped.
 * @param onEnterLottery Called when a camper chooses the lottery action from their menu.
 * @param onDeleteSite Called with the app-policy reason the admin picked for the deletion,
 *     after they confirm deleting the site (US 03.01.01).
 * @param onRemoveAttribute Called with one of the listing's own tags or amenities and the
 *     app-policy reason the admin picked for taking it out, after they confirm removing it.
 *     The listing keeps the rest of itself.
 * @param onRemoveImage Called with the app-policy reason the admin picked for removing the
 *     campsite's picture (US 03.03.01). The admin opens it by tapping the picture, which shows
 *     the image settings with a red "Remove image" button and a confirmation pop-up.
 * @param onSeeReviews Called when "See all reviews" is tapped.
 * @param reviewsContent The reviews screen. "See all reviews" swaps it in for the details (the
 *     role's bottom bar stays); it gets a function that closes it and shows the details again.
 *     The system back button closes it too.
 * @param entrantContent Shown to campers in their own "rating and review" card.
 * @param lotteryContent Shown to campers in their own "lottery" card, whose colour and badge
 *     follow [lotteryButtonEnabled] (open when the campsite has an active lottery).
 */
@Composable
fun CampsiteDetailsScreen(
    role: UserRole,
    campsite: CampsiteDetails,
    onBack: () -> Unit,
    onTabSelected: (Screen) -> Unit,
    onEnterLottery: () -> Unit = {},
    lotteryButtonText: String = "Enter Lottery",
    lotteryButtonEnabled: Boolean = true,
    lotteryButtonIsLeave: Boolean = false,
    onDeleteSite: (RemovalReason?) -> Unit = {},
    // Asked with the attribute and the app policy it broke, when an admin removes one tag
    // or amenity of a listing rather than the whole listing.
    onRemoveAttribute: (String, PolicyReason) -> Unit = { _, _ -> },
    onRemoveImage: (RemovalReason?) -> Unit = {},
    onSeeReviews: () -> Unit = {},
    mapPins: List<MapPin> = emptyList(),
    reviewsContent: @Composable (onClose: () -> Unit) -> Unit = {},
    entrantContent: @Composable () -> Unit = {},
    lotteryContent: @Composable () -> Unit = {},
    // The attributes an admin may actually take out of the listing: both the tags the
    // page shows and the amenities it shows, since choosing either one deletes that one.
    // The app names the removable words rather than the menu guessing from what is drawn.
    removableAttributes: List<String> = campsite.tags + campsite.amenities
) {
    val tabs = remember(role) { tabsFor(role) }
    var showAllTags by remember { mutableStateOf(false) }
    var showAllAmenities by remember { mutableStateOf(false) }
    var showCancellationPolicy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var lotteryMenuOpen by remember { mutableStateOf(false) }
    var imageSettingsOpen by remember { mutableStateOf(false) }
    // Only an admin can click the picture, and only if the campsite has one to remove.
    val imageClickable = role == UserRole.ADMIN && campsite.imageUrl.isNotBlank()

    // The admin's delete asks which app policy the site broke before it is deleted
    // (US 03.01.01): confirming the delete opens the reason picker, and the picker is
    // what calls [onDeleteSite] with the reason.
    var pickReason by remember { mutableStateOf(false) }
    // Removing one attribute of a listing is the same two steps as deleting the whole
    // listing: the admin picks the tag or amenity from the ones the page shows, then names
    // the app policy that attribute broke. The attribute is not the admin's judgement left
    // to the owner to guess at.
    var removeAttributeMenuOpen by remember { mutableStateOf(false) }
    var attributePicked by remember { mutableStateOf<String?>(null) }
    var confirmRemoveAttribute by remember { mutableStateOf(false) }
    var attributeReasonPicked by remember { mutableStateOf<PolicyReason?>(null) }
    // "See all reviews" swaps the reviews screen in for the details (the reviews screen
    // is handed through reviewsContent, where the app knows it); the system back button
    // closes it too.
    var showReviews by remember { mutableStateOf(false) }

    // A camper with no active lottery has nothing to put in the Lottery menu, so no strip.
    val showActionStrip = (role == UserRole.CAMPER && lotteryButtonEnabled) || role == UserRole.ADMIN

    var showMap by remember { mutableStateOf(false) }

    BackHandler(enabled = showReviews) { showReviews = false }

    Scaffold(
        containerColor = Color.White,
        bottomBar = { RoleBottomBar(tabs, selectedIndex = 0, onSelect = onTabSelected) }
    ) { padding ->
        if (showMap) {
            Box(Modifier.padding(padding).fillMaxSize()) {
                CampsiteMapScreen(
                    pins = mapPins,
                    focusId = campsite.id,
                    onClose = { showMap = false }
                )
            }
        } else if (showReviews) {
            Box(Modifier.padding(padding).fillMaxSize()) {
                reviewsContent { showReviews = false }
            }
        } else {
            Column(Modifier.padding(padding).fillMaxSize()) {
                // Everything that scrolls
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DetailsHeader(
                        campsite.name,
                        campsite.imageUrl,
                        onBack,
                        onImageClick = if (imageClickable) { { imageSettingsOpen = true } } else null
                    )

                    Column(
                        Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        RatingCard(
                            rating = campsite.rating,
                            reviewCount = campsite.reviewCount,
                            onSeeReviews = {
                                showReviews = true
                                onSeeReviews()
                            }
                        )

                        PriceCard(
                            price = campsite.price,
                            onShowPolicy = { showCancellationPolicy = true }
                        )

                        Row(
                            Modifier.height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            InfoCard("Capacity", "${campsite.capacityGuests} guests", Modifier.weight(1f))
                            InfoCard("Location", campsite.location, Modifier.weight(1f))
                        }

                        if (hasPin(mapPins, campsite.id)) {
                            OutlinedButton(
                                onClick = { showMap = true },
                                modifier = Modifier.fillMaxWidth().testTag("details_view_on_map"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.5.dp, ButtonEnd)
                            ) {
                                Text("View on map", color = ButtonEnd, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (role == UserRole.CAMPER) {
                            LotteryCard(lotteryOpen = lotteryButtonEnabled, content = lotteryContent)
                        }

                        ChipSection("Tags", campsite.tags, "tags", { showAllTags = true })

                        ChipSection("Amenities", campsite.amenities, "amenities", { showAllAmenities = true })

                        AboutSection(campsite.description)

                        if (role == UserRole.CAMPER) {
                            RateCard(content = entrantContent)
                        }
                    }
                }

                // The role's action, in its own strip below the scrolling content
                if (showActionStrip) {
                    Surface(color = Color.White, shadowElevation = 8.dp) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                            when (role) {
                                UserRole.CAMPER -> Column {
                                    GradientBarButton(
                                        text = "Lottery",
                                        modifier = Modifier.fillMaxWidth().testTag("lottery_menu_bar"),
                                        onClick = { lotteryMenuOpen = true }
                                    )
                                    DropdownMenu(
                                        expanded = lotteryMenuOpen,
                                        onDismissRequest = { lotteryMenuOpen = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(lotteryButtonText) },
                                            modifier = Modifier.testTag("lottery_enter"),
                                            onClick = {
                                                lotteryMenuOpen = false
                                                onEnterLottery()
                                            }
                                        )
                                    }
                                }
                                UserRole.ADMIN -> Column {
                                    GradientButton(
                                        text = "Delete Site",
                                        onClick = { confirmDelete = true },
                                        brush = DeleteGradient,
                                        height = 52.dp,
                                        modifier = Modifier.testTag("delete_site")
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    // The menu offers both halves of what the page shows:
                                    // choosing a tag takes it out of the listing's tags and
                                    // choosing an amenity takes it out of the listing's
                                    // amenities. Either is one attribute of the record.
                                    GradientBarButton(
                                        text = "Delete Attribute",
                                        modifier = Modifier.fillMaxWidth().testTag("delete_attribute_menu_bar"),
                                        onClick = { removeAttributeMenuOpen = true }
                                    )
                                    DropdownMenu(
                                        expanded = removeAttributeMenuOpen,
                                        onDismissRequest = { removeAttributeMenuOpen = false }
                                    ) {
                                        removableAttributes.forEach { attribute ->
                                            DropdownMenuItem(
                                                text = { Text(attribute) },
                                                modifier = Modifier.testTag("delete_attribute_choice"),
                                                onClick = {
                                                    removeAttributeMenuOpen = false
                                                    attributePicked = attribute
                                                    confirmRemoveAttribute = true
                                                }
                                            )
                                        }
                                    }
                                }
                                UserRole.OWNER -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    if (imageSettingsOpen && imageClickable) {
        AdminImageRemoval(
            title = campsite.name,
            stored = campsite.imageUrl,
            onRemove = onRemoveImage,
            onDismiss = { imageSettingsOpen = false }
        )
    }

    if (showCancellationPolicy) {
        CancellationPolicyDialog(
            campsiteName = campsite.name,
            policy = campsite.cancellationPolicy,
            onClose = { showCancellationPolicy = false }
        )
    }

    if (showAllTags) {
        ViewAllWordsDialog("Tags", campsite.tags, "tags_close") { showAllTags = false }
    }

    if (showAllAmenities) {
        ViewAllWordsDialog("Amenities", campsite.amenities, "amenities_close") { showAllAmenities = false }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this site?") },
            text = { Text("${campsite.name} will be removed. This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; pickReason = true },
                    modifier = Modifier.testTag("confirm_delete_site")
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(modifier = Modifier.testTag("admin_delete_cancel"), onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    // Second step: the admin says which app policy the site broke before it is deleted.
    if (pickReason) {
        ConfirmRemovalDialog(
            title = "Which policy was broken?",
            message = "${campsite.name} will be permanently deleted and its owner will be told why. " +
                    "This cannot be undone.",
            confirmLabel = "Delete",
            reasonRequired = true,
            onConfirm = { reason ->
                pickReason = false
                onDeleteSite(reason)
            },
            onDismiss = { pickReason = false }
        )
    }

    // Second step of removing one attribute: the admin names the app policy the attribute
    // broke, in the app's own words, and the chosen reason is drawn in the admin's own
    // colour so the pick is visible on the page (the same touch the notification log makes
    // admin copy).
    if (confirmRemoveAttribute) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAttribute = false },
            title = { Text("Delete this attribute?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "The attribute ${attributePicked} will be removed from ${campsite.name} and its owner will be told which policy this broke. This cannot be undone."
                    )
                    Text("Reason (required)", fontSize = 14.sp)
                    PolicyReason.values().forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { attributeReasonPicked = reason },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = attributeReasonPicked == reason,
                                onClick = { attributeReasonPicked = reason }
                            )
                            Text(
                                policyReasonLabel(reason),
                                color =
                                    if (attributeReasonPicked == reason) {
                                        AdminInteractionColor
                                    } else {
                                        BodyGrey
                                    }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = attributeReasonPicked != null,
                    onClick = {
                        val attribute = attributePicked!!
                        val reason = attributeReasonPicked!!
                        confirmRemoveAttribute = false
                        attributePicked = null
                        attributeReasonPicked = null
                        onRemoveAttribute(attribute, reason)
                    },
                    modifier = Modifier.testTag("confirm_delete_attribute")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.testTag("admin_delete_attribute_cancel"),
                    onClick = {
                        confirmRemoveAttribute = false
                        attributePicked = null
                        attributeReasonPicked = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * The top of the page: the campsite's picture (US 02.01.02) behind the back circle and the
 * campsite's name. The green gradient underneath is what shows for a campsite with no
 * picture, or while the picture is still decoding or if it can't be decoded.
 *
 * @param imageData The campsite's picture as stored text (CampsiteDetails.imageUrl); empty if none.
 * @param onImageClick Called when the picture is tapped; null when it is not clickable (only
 * an admin can, to remove it, US 03.03.01).
 */
@Composable
private fun DetailsHeader(name: String, imageData: String, onBack: () -> Unit, onImageClick: (() -> Unit)? = null) {
    var headerModifier = Modifier
        .fillMaxWidth()
        .height(230.dp)
        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
        .background(ScreenGradient)
    headerModifier = headerModifier.testTag("details_header")
    if (onImageClick != null) {
        headerModifier = headerModifier.clickable(onClick = onImageClick)
    }
    Box(headerModifier) {
        // Draws nothing when there is no picture, so the gradient above stays visible.
        StoredImage(
            stored = imageData,
            contentDescription = name,
            modifier = Modifier.fillMaxSize().testTag("details_image"),
            contentScale = ContentScale.Crop
        )
        // Darkens the bottom so the white name stays readable on any picture.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
        )
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White)
                .testTag("details_back")
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) { Text("<", color = ButtonEnd, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        Text(
            text = name,
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        )
    }
}

/**
 * A white rounded card with a soft shadow and a thin border: the building block every
 * section of the page sits in. The content is laid out top to bottom inside it.
 */
@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    background: Color = Color.White,
    borderColor: Color = CardBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = background,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/** The average as a number and five stars, with the link that opens the reviews screen. */
@Composable
private fun RatingCard(rating: Double, reviewCount: Int, onSeeReviews: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (reviewCount > 0) {
                Text(String.format(Locale.US, "%.1f", rating), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(5) { i ->
                    val filled = i < rating.roundToInt()
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(if (filled) StarTeal else FieldGrey),
                        contentAlignment = Alignment.Center
                    ) { StarGlyph(Modifier.size(13.dp)) }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "See all $reviewCount reviews",
                fontSize = 13.sp,
                color = LinkBlue,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .testTag("see_reviews")
                    .clickable(onClick = onSeeReviews)
                    .padding(vertical = 8.dp)
            )
        }
    }
}

/**
 * The price on a bold green card, with the button that opens the owner's cancellation policy
 * in a pop-up. A price of 0 means the owner never set one, so the card says it is not listed.
 */
@Composable
private fun PriceCard(price: Double, onShowPolicy: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ButtonGradient)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "PRICE",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
            color = Color(0xCCFFFFFF)
        )
        Text(
            text = priceText(price),
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.testTag("details_price")
        )
        Button(
            onClick = onShowPolicy,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = ButtonEnd),
            modifier = Modifier.testTag("cancellation_policy_button")
        ) {
            Text("Cancellation policy", fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * The pop-up that shows the owner's cancellation policy. The text scrolls inside the pop-up
 * when it is long, so the Close button always stays on screen.
 */
@Composable
private fun CancellationPolicyDialog(campsiteName: String, policy: String, onClose: () -> Unit) {
    var shownText = policy
    if (policy.isBlank()) {
        shownText = "The owner has not provided a cancellation policy for this campsite."
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Cancellation policy") },
        text = {
            Column {
                Text(campsiteName, fontSize = 13.sp, color = Color.Gray)
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = shownText,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = BodyGrey,
                        modifier = Modifier.testTag("cancellation_policy_text")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.testTag("cancellation_policy_close"), onClick = onClose) {
                Text("Close")
            }
        }
    )
}

/** A small rounded card with a grey label above a bold value. */
@Composable
private fun InfoCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(CardTint)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, fontSize = 11.sp, color = Color.Gray)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2)
    }
}

/**
 * The campsite lottery card (campers only). Its colour and badge show at a glance whether the
 * campsite has an open lottery: green and "OPEN" or grey and "CLOSED". The status text and
 * any join or leave message are the [content] drawn underneath.
 */
@Composable
private fun LotteryCard(lotteryOpen: Boolean, content: @Composable () -> Unit) {
    var cardColor = LotteryClosedTint
    var pillColor = LotteryClosedPill
    var pillText = "CLOSED"
    if (lotteryOpen) {
        cardColor = LotteryOpenTint
        pillColor = ButtonEnd
        pillText = "OPEN"
    }
    SectionCard(modifier = Modifier.testTag("lottery_card"), background = cardColor) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Campsite lottery")
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(pillColor)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    pillText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.testTag("lottery_badge")
                )
            }
        }
        content()
    }
}

/** The camper's own card with the rating stars and the review box. */
@Composable
private fun RateCard(content: @Composable () -> Unit) {
    SectionCard(
        modifier = Modifier.testTag("rating_card"),
        background = RateTint,
        borderColor = RateBorder
    ) {
        content()
    }
}

/** A bold heading for one block of the page, with a small green bar in front of it. */
@Composable
private fun SectionTitle(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(ButtonStart, ButtonEnd)))
        )
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * One chip section of the page, as its own card: its heading, the first few words as chips,
 * and the eye button that opens the full list. The listing's tags and its amenities are
 * SEPARATE sections so a person reading the page can tell what the site claims from what it
 * offers, and an admin can take either one out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipSection(headingWords: String, words: List<String>, tagStem: String, onViewAll: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(headingWords)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(EyePink)
                    .testTag("see_$tagStem")
                    .clickable(onClick = onViewAll)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EyeGlyph(Modifier.size(16.dp), color = Color(0xFF7A2E2E))
                Text("View all ${headingWords.lowercase()}", fontSize = 11.sp, color = Color(0xFF7A2E2E))
            }
        }
        if (words.isEmpty()) {
            Text("No ${headingWords.lowercase()} yet", fontSize = 13.sp, color = Color.Gray)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (word in words.take(SECTION_WORDS_SHOWN)) {
                    TagChip(word)
                }
            }
        }
    }
}

/** The full list a chip section's eye button opens, for either section. */
@Composable
private fun ViewAllWordsDialog(headingWords: String, words: List<String>, closeTag: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(headingWords) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                words.forEach { TagChip(it) }
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.testTag(closeTag), onClick = onClose) { Text("Close") }
        }
    )
}

/** The description text under its heading, as its own card. */
@Composable
private fun AboutSection(description: String) {
    SectionCard {
        SectionTitle("About this campsite")
        if (description.isBlank()) {
            Text("No description provided.", fontSize = 14.sp, color = Color.Gray)
        } else {
            Text(description, fontSize = 14.sp, lineHeight = 21.sp, color = BodyGrey)
        }
    }
}

@Composable
private fun TagChip(label: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(CardTint)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) { Text(label, fontSize = 12.sp, color = ButtonEnd) }
}