package com.example.practicelistening.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.practicelistening.model.TimedSentence
import com.example.practicelistening.ui.components.AudioWaveform
import com.example.practicelistening.ui.components.TimedSentenceItem

private val demoSentences = listOf(
    TimedSentence("0:00", "It is a sunny day.", "Es un día soleado."),
    TimedSentence("0:05", "The sky is completely clear.", "El cielo está completamente despejado."),
    TimedSentence("0:10", "People are walking through the park.", "Las personas caminan por el parque."),
    TimedSentence("0:16", "Some children are playing outside.", "Algunos niños están jugando afuera."),
    TimedSentence("0:22", "It is a perfect day for a picnic.", "Es un día perfecto para un picnic."),
    TimedSentence("0:28", "A gentle breeze is moving the trees.", "Una brisa suave mueve los árboles."),
    TimedSentence("0:34", "The weather is warm and comfortable.", "El clima es cálido y agradable."),
    TimedSentence("0:40", "A family is sitting on the grass.", "Una familia está sentada sobre el césped."),
    TimedSentence("0:46", "Everyone seems to be enjoying the afternoon.", "Todos parecen estar disfrutando la tarde."),
    TimedSentence("0:52", "The day ends with a beautiful sunset.", "El día termina con un hermoso atardecer.")
)

@Composable
fun PracticeScreen(modifier: Modifier = Modifier) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showTranslations by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Un día soleado",
                style = MaterialTheme.typography.headlineSmall
            )
            Box(
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Más opciones"
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Editar") },
                        onClick = { menuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Borrar") },
                        onClick = { menuExpanded = false }
                    )
                }
            }
        }
        AudioWaveform(
            modifier = Modifier.padding(vertical = 16.dp),
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Oraciones",
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(onClick = { showTranslations = !showTranslations }) {
                Icon(
                    imageVector = if (showTranslations) {
                        Icons.Default.Visibility
                    } else {
                        Icons.Default.VisibilityOff
                    },
                    contentDescription = if (showTranslations) {
                        "Ocultar traducciones"
                    } else {
                        "Mostrar traducciones"
                    }
                )
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(demoSentences) { sentence ->
                TimedSentenceItem(
                    sentence = sentence,
                    showTranslation = showTranslations
                )
            }
        }
        PlaybackControls(
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
    }
}

@Composable
private fun PlaybackControls(modifier: Modifier = Modifier) {
    var isPlaying by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.wrapContentWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {},
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Oración anterior"
            )
        }
        IconButton(
            onClick = { isPlaying = !isPlaying },
            modifier = Modifier.size(67.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) {
                    Icons.Default.Pause
                } else {
                    Icons.Default.PlayArrow
                },
                contentDescription = if (isPlaying) "Pausar" else "Reproducir"
            )
        }
        IconButton(
            onClick = {},
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Oración siguiente"
            )
        }
    }
}
