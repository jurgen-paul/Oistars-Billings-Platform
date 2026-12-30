package com.example.ui.screens.book

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.SleekMutedText
import com.example.util.GoogleFormHelper

/**
 * Book Chapter 3: Owner-configured Google Form for new-client intake, onboarding, or feedback.
 * Validates strictly to HTTPS Google Forms URLs (docs.google.com/forms/... or forms.gle/...).
 */
@Composable
fun GoogleFormPage(
    savedUrl: String,
    companyName: String,
    onSaveUrl: (String) -> Unit,
    onOpenForm: (String) -> Unit,
    onShareForm: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var urlInput by remember(savedUrl) { mutableStateOf(savedUrl) }
    val trimmed = remember(urlInput) { urlInput.trim() }
    val isValid = remember(trimmed) { GoogleFormHelper.isValidGoogleFormUrl(trimmed) }
    val savedIsValid = remember(savedUrl) { GoogleFormHelper.isValidGoogleFormUrl(savedUrl) }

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
            .testTag("book_page_google_form"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Google Form",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Client Intake Google Form",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                            )
                            Text(
                                text = if (savedIsValid) "Active & ready to share" else "Link your own Google Form",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (savedIsValid) OistarsGreenSuccess else SleekMutedText,
                                fontWeight = if (savedIsValid) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                    Text(
                        text = "Collect new client billing details, tax IDs, or onboarding feedback using your Google Form and share the link straight from $companyName.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                    )
                }
            }
        }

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
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Google Form URL") },
                        placeholder = { Text("https://docs.google.com/forms/d/e/.../viewform") },
                        singleLine = true,
                        isError = trimmed.isNotEmpty() && !isValid,
                        trailingIcon = {
                            if (urlInput.isNotEmpty()) {
                                IconButton(onClick = { urlInput = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear URL", modifier = Modifier.size(20.dp))
                                }
                            }
                        },
                        supportingText = {
                            when {
                                trimmed.isEmpty() -> Text("Accepts https://docs.google.com/forms/... or https://forms.gle/...")
                                isValid -> Text(
                                    "Valid HTTPS Google Form link",
                                    color = OistarsGreenSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                                else -> Text("Must be a valid HTTPS docs.google.com/forms or forms.gle URL.")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_form_url_input")
                    )

                    Button(
                        onClick = { onSaveUrl(trimmed) },
                        enabled = trimmed.isEmpty() || isValid,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("google_form_save_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (trimmed.isEmpty() && savedUrl.isNotEmpty()) "Remove Saved Link" else "Save Form Link", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenForm(if (isValid) trimmed else savedUrl) },
                            enabled = isValid || savedIsValid,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("google_form_open_button")
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Form", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { onShareForm(if (isValid) trimmed else savedUrl) },
                            enabled = isValid || savedIsValid,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("google_form_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Empty-state setup tips
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Recommended Intake Fields",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "• Business name, billing contact, and email\n• Preferred invoice currency (USD, EUR, GBP, etc.)\n• Tax/VAT number and billing address\n• Preferred payment schedule (One-time, Monthly, Annual)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SleekMutedText
                    )
                }
            }
        }
    }
}
