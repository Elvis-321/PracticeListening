package com.example.practicelistening.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.practicelistening.model.TimedSentence
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.AppSemanticColors

@Composable
fun TimedSentenceItem(
    sentence: TimedSentence,
    showOriginal: Boolean = true,
    showTranslation: Boolean = true,
    isActive: Boolean = false,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (isActive) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                } else {
                    Modifier
                }
            )
            .padding(
                horizontal = AppSpacing.cardContent,
                vertical = AppSpacing.itemGap
            )
    ) {
        Text(
            text = sentence.timestamp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            style = MaterialTheme.typography.labelLarge
        )
        if (showOriginal || showTranslation) {
            Spacer(modifier = Modifier.width(AppSpacing.sectionGap))
            Column(modifier = Modifier.weight(1f)) {
                if (showOriginal) {
                    Text(
                        text = sentence.original,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                if (showTranslation) {
                    Text(
                        text = sentence.translation,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        if (isHighlighted) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = "Oración destacada",
                tint = AppSemanticColors.Highlight,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
    }
}
