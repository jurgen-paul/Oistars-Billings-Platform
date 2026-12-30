package com.example.ui.screens.book

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.AccountSettings
import com.example.data.repository.ThemeMode
import com.example.util.GoogleFormHelper
import com.example.util.PayoutStatus
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class BookChapter(
    val title: String,
    val shortTitle: String,
    val icon: ImageVector
)

private val BOOK_CHAPTERS = listOf(
    BookChapter("Payout Destination", "Payout", Icons.Default.AccountBalance),
    BookChapter("Account Settings", "Account", Icons.Default.ManageAccounts),
    BookChapter("Google Form", "Form", Icons.Default.Description),
    BookChapter("Documents & Manuals", "Docs", Icons.Default.MenuBook)
)

/**
 * Book-style HorizontalPager combining Payout Destination, Account Settings (for new users),
 * Google Form intake link, and offline Documents into smooth swipeable, scrollable chapters.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessBookScreen(
    initialPage: Int = 0,
    settings: AccountSettings,
    invoiceCount: Int,
    payoutStatus: PayoutStatus?,
    isPayoutLoading: Boolean,
    payoutError: String?,
    payoutSuccessMessage: String?,
    isPayoutBackendConfigured: Boolean,
    hasSavedBackendKey: Boolean,
    supportedCountries: List<String>,
    supportedCurrencies: List<String>,
    normalizeIban: (String) -> String,
    formatIbanDisplay: (String) -> String,
    isValidIban: (String) -> Boolean,
    defaultCurrencyForIban: (String) -> String,
    onNavigateBack: () -> Unit,
    onRefreshPayout: () -> Unit,
    onClearPayoutFeedback: () -> Unit,
    onStartOnboarding: (country: String, email: String?) -> Unit,
    onOpenDashboard: () -> Unit,
    onLinkIbanWithAdminKey: (
        adminApiKey: String,
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onLinkIbanWithSavedKey: (
        iban: String,
        accountHolderName: String,
        currency: String,
        accountHolderType: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onSaveAccountProfile: (
        companyName: String,
        ownerName: String,
        ownerEmail: String,
        defaultCurrency: String,
        acceptedTerms: Boolean
    ) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSaveGoogleFormUrl: (String) -> Unit,
    onOpenGoogleForm: (String) -> Unit,
    onShareGoogleForm: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    val safeInitial = initialPage.coerceIn(0, BOOK_CHAPTERS.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { BOOK_CHAPTERS.size })
    val scope = rememberCoroutineScope()
    val currentChapter = BOOK_CHAPTERS[pagerState.currentPage]
    val progress = (pagerState.currentPage + 1f + pagerState.currentPageOffsetFraction)
        .coerceIn(1f, BOOK_CHAPTERS.size.toFloat()) / BOOK_CHAPTERS.size.toFloat()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("business_book_screen"),
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("book_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to dashboard"
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = currentChapter.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                            )
                            Text(
                                text = "Page ${pagerState.currentPage + 1} of ${BOOK_CHAPTERS.size} • Swipe to turn",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )

                // Slim chapter navigation pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BOOK_CHAPTERS.forEachIndexed { index, chapter ->
                        val selected = pagerState.currentPage == index
                        FilterChip(
                            selected = selected,
                            onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                            leadingIcon = {
                                Icon(
                                    imageVector = chapter.icon,
                                    contentDescription = chapter.shortTitle,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "${index + 1}. ${chapter.shortTitle}",
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("book_chapter_chip_${chapter.shortTitle.lowercase()}")
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                            }
                        },
                        enabled = pagerState.currentPage > 0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("book_prev_page_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Prev")
                    }

                    // Page indicator dots
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        repeat(BOOK_CHAPTERS.size) { index ->
                            val active = pagerState.currentPage == index
                            Box(
                                modifier = Modifier
                                    .size(width = if (active) 20.dp else 7.dp, height = 7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (pagerState.currentPage < BOOK_CHAPTERS.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            } else {
                                onNavigateBack()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("book_next_page_button")
                    ) {
                        Text(if (pagerState.currentPage < BOOK_CHAPTERS.lastIndex) "Next" else "Done")
                        if (pagerState.currentPage < BOOK_CHAPTERS.lastIndex) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .fillMaxHeight()
                    .testTag("business_book_pager")
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                            val absOffset = abs(pageOffset)
                            cameraDistance = 16f * density
                            rotationY = pageOffset * -9f
                            scaleX = 1f - (absOffset * 0.035f)
                            scaleY = 1f - (absOffset * 0.035f)
                            alpha = 1f - (absOffset * 0.22f)
                        }
                ) {
                    when (page) {
                        0 -> UnifiedPayoutPage(
                            defaultCompanyName = settings.companyName,
                            defaultOwnerEmail = settings.ownerEmail,
                            payoutStatus = payoutStatus,
                            isLoading = isPayoutLoading,
                            errorMessage = payoutError,
                            successMessage = payoutSuccessMessage,
                            isBackendConfigured = isPayoutBackendConfigured,
                            hasSavedBackendKey = hasSavedBackendKey,
                            supportedCountries = supportedCountries,
                            supportedCurrencies = supportedCurrencies,
                            normalizeIban = normalizeIban,
                            formatIbanDisplay = formatIbanDisplay,
                            isValidIban = isValidIban,
                            defaultCurrencyForIban = defaultCurrencyForIban,
                            onRefresh = onRefreshPayout,
                            onClearFeedback = onClearPayoutFeedback,
                            onStartOnboarding = onStartOnboarding,
                            onOpenDashboard = onOpenDashboard,
                            onLinkIbanWithAdminKey = onLinkIbanWithAdminKey,
                            onLinkIbanWithSavedKey = onLinkIbanWithSavedKey
                        )
                        1 -> AccountSettingsPage(
                            settings = settings,
                            hasSavedBackendKey = hasSavedBackendKey,
                            isPayoutLinked = payoutStatus?.destination != null,
                            hasValidGoogleForm = GoogleFormHelper.isValidGoogleFormUrl(settings.googleFormUrl),
                            onSaveProfile = onSaveAccountProfile,
                            onThemeModeChange = onThemeModeChange,
                            onJumpToPage = { target ->
                                scope.launch { pagerState.animateScrollToPage(target) }
                            }
                        )
                        2 -> GoogleFormPage(
                            savedUrl = settings.googleFormUrl,
                            companyName = settings.companyName,
                            onSaveUrl = onSaveGoogleFormUrl,
                            onOpenForm = onOpenGoogleForm,
                            onShareForm = onShareGoogleForm
                        )
                        3 -> DocumentsPage(invoiceCount = invoiceCount)
                    }
                }
            }
        }
    }
}
