package com.transcripto.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.transcripto.core.util.debouncedClickable
import com.transcripto.ui.theme.*

@Composable
fun CommonTranscriptCard(
    title: String,
    date: String,
    duration: String,
    statusLabel: String,
    statusBgColor: Color,
    statusTextColor: Color,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "card_scale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .debouncedClickable { onClick() },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Assign icons dynamically based on titles to feel premium
            val titleLower = title.lowercase()
            val categoryIcon = when {
                titleLower.contains("alpha") || titleLower.contains("strategy") || titleLower.contains("review") || titleLower.contains("roadmap") -> Icons.Default.Assessment
                titleLower.contains("interview") || titleLower.contains("standup") || titleLower.contains("podcast") -> Icons.Default.Hearing
                titleLower.contains("ethics") || titleLower.contains("lecture") || titleLower.contains("class") -> Icons.Default.School
                else -> Icons.AutoMirrored.Filled.Article
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Primary99),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = null,
                    tint = Primary10,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextHeader,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$date •",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextBody
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = duration,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextBody
                )
            }

            // Status chip pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(statusBgColor)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = statusTextColor,
                    letterSpacing = 0.3.sp
                )
            }

            IconButton(onClick = onDeleteClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete transcript",
                    tint = NeutralGray,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
