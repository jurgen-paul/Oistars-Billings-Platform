package com.example.ui.screens.book

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AccountSettings
import com.example.data.repository.AccountSettingsRepository
import com.example.data.repository.ThemeMode
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.SleekMutedText

/**
 * Book Chapter 2: Account Settings & New-User Onboarding Checklist (persisted locally via DataStore).
 */
@Composable
fun AccountSettingsPage(
    settings: AccountSettings,
    hasSavedBackendKey: Boolean,
    isPayoutLinked: Boolean,
    hasValidGoogleForm: Boolean,
    onSaveProfile: (
        companyName: String,
        ownerName: String,
        ownerEmail: String,
        defaultCurrency: String,
        acceptedTerms: Boolean
    ) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var companyName by remember(settings.companyName) { mutableStateOf(settings.companyName) }
    var ownerName by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var ownerEmail by remember(settings.ownerEmail) { mutableStateOf(settings.ownerEmail) }
    var defaultCurrency by remember(settings.defaultCurrency) { mutableStateOf(settings.defaultCurrency) }
    var acceptedTerms by remember(settings.acceptedTerms) { mutableStateOf(settings.acceptedTerms) }

    val completedSteps = listOf(
        settings.onboardingCompleted,
        hasSavedBackendKey,
        isPayoutLinked,
        hasValidGoogleForm
    ).count { it }
    val progress = completedSteps / 4f

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.surface
        )
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("book_page_account"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        // New-User Setup Progress Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroBrush)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "New Account Setup",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                            )
                            Text(
                                text = "$completedSteps of 4 chapters completed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            )
                        }
                        Surface(
                            color = (if (completedSteps == 4) OistarsGreenSuccess else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (completedSteps == 4) OistarsGreenSuccess else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )

                    ChecklistRow("Business profile & terms", settings.onboardingCompleted) {}
                    ChecklistRow("Server API key saved", hasSavedBackendKey) { onJumpToPage(0) }
                    ChecklistRow("IBAN payout destination linked", isPayoutLinked) { onJumpToPage(0) }
                    ChecklistRow("Google Form intake link set", hasValidGoogleForm) { onJumpToPage(2) }
                }
            }
        }

        // Business Profile Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Business Profile",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )

                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("Business / Company Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_company_name_input")
                    )

                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = { Text("Owner Full Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_owner_name_input")
                    )

                    OutlinedTextField(
                        value = ownerEmail,
                        onValueChange = { ownerEmail = it },
                        label = { Text("Owner Contact Email") },
                        placeholder = { Text("you@yourbusiness.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_owner_email_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Default Currency",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccountSettingsRepository.SUPPORTED_CURRENCIES.forEach { curr ->
                                FilterChip(
                                    selected = defaultCurrency == curr,
                                    onClick = { defaultCurrency = curr },
                                    label = { Text(curr, fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = acceptedTerms,
                            onCheckedChange = { acceptedTerms = it },
                            modifier = Modifier.testTag("account_accept_terms_checkbox")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "I accept the Privacy Policy & Data User Agreement",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            TextButton(
                                onClick = { onJumpToPage(3) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Read in Documents Chapter", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onSaveProfile(
                                companyName,
                                ownerName,
                                ownerEmail,
                                defaultCurrency,
                                acceptedTerms
                            )
                        },
                        enabled = companyName.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("account_save_profile_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Account Settings", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Theme Mode Switcher Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("account_theme_${mode.name.lowercase()}")
                            ) {
                                Text(mode.label, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Text(
                        text = "Saved locally on your device. No account login required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SleekMutedText
                    )
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    label: String,
    done: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background((if (done) OistarsGreenSuccess else OistarsOrangePending).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (done) Icons.Default.Check else Icons.Default.Circle,
                    contentDescription = if (done) "Completed" else "Pending",
                    tint = if (done) OistarsGreenSuccess else OistarsOrangePending,
                    modifier = Modifier.size(if (done) 13.dp else 7.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (!done) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Go", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
