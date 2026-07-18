package com.example.practicelistening

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.practicelistening.ui.screens.PracticeScreen
import com.example.practicelistening.ui.screens.SettingsScreen
import com.example.practicelistening.ui.theme.PracticeListeningTheme
import com.example.practicelistening.ui.theme.ThemeVariant

private data class NavigationItem(
    val label: String,
    val icon: ImageVector
)

private data class PracticeItem(
    val title: String,
    val description: String,
    val color: Color
)

private val navigationItems = listOf(
    NavigationItem("Inicio", Icons.Default.Home),
    NavigationItem("Practicar", Icons.Default.PlayArrow),
    NavigationItem("Ajustes", Icons.Default.Settings)
)

private val demoPractices = listOf(
    PracticeItem("Un día soleado", "Práctica de comprensión auditiva", Color(0xFFE3F2FD)),
    PracticeItem("Una mañana en la ciudad", "Conversaciones cotidianas", Color(0xFFE8F5E9)),
    PracticeItem("El viaje en tren", "Comprensión de diálogos", Color(0xFFFFF3E0)),
    PracticeItem("Una entrevista de trabajo", "Inglés para situaciones profesionales", Color(0xFFF3E5F5)),
    PracticeItem("La receta de la abuela", "Vocabulario sobre comida", Color(0xFFFFEBEE)),
    PracticeItem("Un paseo por el parque", "Descripción de lugares", Color(0xFFE0F2F1)),
    PracticeItem("Noticias del día", "Comprensión de noticias", Color(0xFFFFF8E1)),
    PracticeItem("Una llamada importante", "Práctica de conversaciones telefónicas", Color(0xFFEDE7F6)),
    PracticeItem("El concierto del sábado", "Conversación sobre actividades", Color(0xFFFCE4EC)),
    PracticeItem("Planes para las vacaciones", "Vocabulario sobre viajes", Color(0xFFE1F5FE))
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var selectedTheme by remember { mutableStateOf(ThemeVariant.LightBlue) }
            PracticeListeningTheme(themeVariant = selectedTheme) {
                PracticeListeningApp(
                    selectedTheme = selectedTheme,
                    onThemeSelected = { selectedTheme = it }
                )
            }
        }
    }
}

@Composable
fun PracticeListeningApp(
    selectedTheme: ThemeVariant = ThemeVariant.LightBlue,
    onThemeSelected: (ThemeVariant) -> Unit = {}
) {
    var selectedItem by remember { mutableIntStateOf(0) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                navigationItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedItem == index,
                        onClick = { selectedItem = index },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label
                            )
                        },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavigationScreen(
            selectedItem = selectedItem,
            selectedTheme = selectedTheme,
            onThemeSelected = onThemeSelected,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun NavigationScreen(
    selectedItem: Int,
    selectedTheme: ThemeVariant,
    onThemeSelected: (ThemeVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    val titles = listOf("Inicio", "Practicar", "Ajustes")
    val descriptions = listOf(
        "Continúa con tu próxima práctica de listening.",
        "Elige un ejercicio para entrenar tu comprensión auditiva.",
        "Configura tu nivel, objetivos y preferencias."
    )

    if (selectedItem == 0) {
        HomeScreen(modifier)
    } else if (selectedItem == 1) {
        PracticeScreen(modifier)
    } else if (selectedItem == 2) {
        SettingsScreen(
            selectedTheme = selectedTheme,
            onThemeSelected = onThemeSelected,
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = titles[selectedItem],
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = descriptions[selectedItem],
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun HomeScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Mis prácticas",
            style = MaterialTheme.typography.headlineMedium
        )
        IconButton(onClick = {}) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Añadir práctica"
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(demoPractices) { practice ->
                PracticeCard(
                    title = practice.title,
                    description = practice.description,
                    color = practice.color
                )
            }
        }
    }
}

@Composable
private fun PracticeCard(title: String, description: String, color: Color) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = color,
            contentColor = Color(0xFF1C1B1F)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Box {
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
    }
}

@Preview(showBackground = true)
@Composable
fun PracticeListeningPreview() {
    PracticeListeningTheme {
        PracticeListeningApp()
    }
}
