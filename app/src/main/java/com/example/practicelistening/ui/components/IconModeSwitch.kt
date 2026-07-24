package com.example.practicelistening.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class IconModeOption<T>(
    val value: T,
    val icon: ImageVector,
    val contentDescription: String
)

@Composable
fun <T> IconModeSwitch(
    selectedValue: T,
    options: List<IconModeOption<T>>,
    onSelected: (T) -> Unit,
    onOptionLongClick: ((T) -> Unit)? = null,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    buttonSize: Dp = 48.dp
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(buttonSize / 2),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            options.forEach { option ->
                val selected = option.value == selectedValue
                Box(
                    modifier = Modifier
                        .size(buttonSize)
                        .clip(RoundedCornerShape(buttonSize / 2))
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            }
                        )
                        .combinedClickable(
                            onClick = { onSelected(option.value) },
                            onLongClick = onOptionLongClick?.let { callback ->
                                { callback(option.value) }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = option.contentDescription,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}
