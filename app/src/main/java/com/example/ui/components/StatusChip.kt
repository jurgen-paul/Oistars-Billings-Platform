package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun StatusChip(
    status: String,
    modifier: Modifier = Modifier
) {
    val (backgroundColor, textColor) = when (status) {
        "Paid" -> Color(0xFFD1FAE5) to Color(0xFF065F46)
        "Sent" -> Color(0xFFE0F2FE) to Color(0xFF075985)
        "Overdue" -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
        "Draft" -> Color(0xFFF3F4F6) to Color(0xFF374151)
        "Processing" -> Color(0xFFFEF3C7) to Color(0xFF92400E)
        "Cancelled" -> Color(0xFFF3F4F6) to Color(0xFF6B7280)
        else -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = status.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.5.sp
            ),
            color = textColor
        )
    }
}
