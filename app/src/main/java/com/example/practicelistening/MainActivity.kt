package com.example.practicelistening

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.practicelistening.ui.theme.PracticeListeningTheme

private data class NavigationItem(
    val label: String,
    val icon: ImageVector
)

private val navigationItems = listOf(
    NavigationItem("Inicio", Icons.Default.Home),
    NavigationItem("Practicar", Icons.Default.PlayArrow),
    NavigationItem("Progreso", Icons.Default.ShowChart),
    NavigationItem("Perfil", Icons.Default.Person)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PracticeListeningTheme {
                PracticeListeningApp()
            }
        }
    }
}

@Composable
fun PracticeListeningApp() {
    var selectedItem by remember { mutableIntStateOf(0) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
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
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun NavigationScreen(selectedItem: Int, modifier: Modifier = Modifier) {
    val titles = listOf("Inicio", "Practicar", "Progreso", "Perfil")
    val descriptions = listOf(
        "Continúa con tu próxima práctica de listening.",
        "Elige un ejercicio para entrenar tu comprensión auditiva.",
        "Aquí podrás consultar tu evolución y tus logros.",
        "Configura tu nivel, objetivos y preferencias."
    )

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

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    PracticeListeningTheme {
        PracticeListeningApp()
    }
}
