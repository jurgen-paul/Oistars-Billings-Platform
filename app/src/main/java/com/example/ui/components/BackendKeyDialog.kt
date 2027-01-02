package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.repository.StripePayoutRepository
import com.example.ui.theme.OistarsGreenSuccess
import com.example.ui.theme.OistarsOrangePending
import com.example.ui.theme.SleekMutedText
import com.example.util.BackendHealth
import com.example.util.StripeCheckoutClient

@Composable
fun BackendKeyDialog(
    initialUrl: String = "",
    hasSavedKey: Boolean = false,
    onTestUrl: (url: String, onResult: (Result<BackendHealth>) -> Unit) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    onSave: (String) -> Unit = {},
    onSaveConfig: ((url: String, apiKey: String) -> Unit)? = null
) {
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var key by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Result<BackendHealth>?>(null) }

    val trimmedUrl = urlInput.trim()
    val urlValid = trimmedUrl.isEmpty() || StripeCheckoutClient.normalizeOrigin(trimmedUrl) != null
    val trimmedKey = key.trim()
    val keyValid = (trimmedKey.isEmpty() && hasSavedKey) ||
        trimmedKey.length >= StripePayoutRepository.MIN_ADMIN_KEY_LENGTH ||
        (onSaveConfig != null && trimmedKey.isEmpty() && urlValid)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Checkout Backend & API Key",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        testResult = null
                    },
                    label = { Text("CHECKOUT_BACKEND_URL") },
                    placeholder = { Text("https://api.your-domain.nl") },
                    supportingText = {
                        Text(
                            if (trimmedUrl.isNotEmpty() && !urlValid) {
                                "Use https:// for live servers, or http://10.0.2.2:8000 / http://localhost:8000 locally."
                            } else {
                                "Overrides .env CHECKOUT_BACKEND_URL on this device."
                            }
                        )
                    },
                    isError = trimmedUrl.isNotEmpty() && !urlValid,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backend_url_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            isTesting = true
                            testResult = null
                            onTestUrl(trimmedUrl) { result ->
                                isTesting = false
                                testResult = result
                            }
                        },
                        enabled = !isTesting && trimmedUrl.isNotEmpty() && urlValid,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backend_url_test_button")
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test /api/health")
                        }
                    }

                    Text(
                        text = if (trimmedUrl.isEmpty()) "Using .env default" else "HTTPS enforced",
                        style = MaterialTheme.typography.labelSmall,
                        color = SleekMutedText
                    )
                }

                testResult?.let { result ->
                    result.onSuccess { health ->
                        Surface(
                            color = OistarsGreenSuccess.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Connected",
                                        tint = OistarsGreenSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Backend reachable",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = OistarsGreenSuccess
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append("Checkout: ${if (health.checkoutConfigured) "Ready" else "Missing Stripe key"}")
                                        append(" • Payout: ${if (health.payoutConfigured) "Ready" else "Missing key"}")
                                        append("\nAdmin Key: ${if (health.adminKeyConfigured) "Set" else "Missing"}")
                                        append(" • ING: ${if (health.balancesConfigured) "Set" else "Optional"}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }.onFailure { err ->
                        Surface(
                            color = OistarsOrangePending.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Connection failed",
                                    tint = OistarsOrangePending,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = err.message ?: "Unable to reach backend.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OistarsOrangePending
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("ADMIN_API_KEY from your server") },
                    supportingText = {
                        Text(
                            if (hasSavedKey) {
                                "Saved key active. Leave blank unless replacing it."
                            } else {
                                "At least 32 characters. Stored locally and excluded from backups."
                            }
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backend_key_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (onSaveConfig != null) {
                        onSaveConfig(trimmedUrl, trimmedKey)
                    } else {
                        onSave(trimmedKey)
                    }
                },
                enabled = urlValid && keyValid,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("backend_key_save_button")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("backend_key_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
