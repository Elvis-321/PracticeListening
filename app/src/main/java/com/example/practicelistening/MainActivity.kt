package com.example.practicelistening

import android.app.Application
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.practicelistening.domain.model.ListeningContent
import com.example.practicelistening.domain.model.ThemeVariant
import com.example.practicelistening.ui.home.HomeScreen
import com.example.practicelistening.ui.home.HomeViewModel
import com.example.practicelistening.ui.home.HomeViewModelFactory
import com.example.practicelistening.ui.home.MediaImportProgressDialog
import com.example.practicelistening.ui.practice.PracticeAction
import com.example.practicelistening.ui.practice.PracticeUiState
import com.example.practicelistening.ui.practice.PracticeViewModel
import com.example.practicelistening.ui.practice.PracticeViewModelFactory
import com.example.practicelistening.ui.screens.PracticeScreen
import com.example.practicelistening.ui.screens.SettingsScreen
import com.example.practicelistening.ui.settings.ThemeViewModel
import com.example.practicelistening.ui.settings.ThemeViewModelFactory
import com.example.practicelistening.ui.theme.PracticeListeningTheme

private data class NavigationItem(
    val label: String,
    val icon: ImageVector
)

private val navigationItems = listOf(
    NavigationItem("Inicio", Icons.Default.Home),
    NavigationItem("Practicar", Icons.Default.PlayArrow),
    NavigationItem("Ajustes", Icons.Default.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).show(
            WindowInsetsCompat.Type.statusBars()
        )
        setContent {
            val appContainer = remember {
                (application as PracticeListeningApplication).container
            }
            val themeViewModel: ThemeViewModel = viewModel(
                factory = remember(appContainer) {
                    ThemeViewModelFactory(appContainer.themeRepository)
                }
            )
            val selectedTheme by themeViewModel.selectedTheme.collectAsStateWithLifecycle()
            PracticeListeningTheme(themeVariant = selectedTheme) {
                PracticeListeningApp(
                    selectedTheme = selectedTheme,
                    onThemeSelected = themeViewModel::selectTheme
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
    val context = LocalContext.current
    val appContainer = remember(context) {
        (context.applicationContext as PracticeListeningApplication).container
    }
    val homeViewModel: HomeViewModel = viewModel(
        factory = remember(appContainer) {
            HomeViewModelFactory(appContainer.contentRepository)
        }
    )
    val practiceViewModel: PracticeViewModel = viewModel(
        factory = remember(appContainer) {
            PracticeViewModelFactory(
                application = context.applicationContext as Application,
                repository = appContainer.practiceRepository
            )
        }
    )
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val practiceState by practiceViewModel.uiState.collectAsStateWithLifecycle()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(homeViewModel::importContent)
    }

    LaunchedEffect(homeState.message) {
        val message = homeState.message ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        homeViewModel.consumeMessage()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            AppNavigationBar(
                selectedItem = selectedItem,
                onItemSelected = { index ->
                    if (selectedItem == PRACTICE_INDEX && index != PRACTICE_INDEX) {
                        practiceViewModel.onAction(PracticeAction.Pause)
                    }
                    selectedItem = index
                }
            )
        }
    ) { innerPadding ->
        NavigationScreen(
            selectedItem = selectedItem,
            selectedTheme = selectedTheme,
            onThemeSelected = onThemeSelected,
            onAddPractice = {
                filePicker.launch(arrayOf("audio/*", "video/*"))
            },
            onUpdateContent = homeViewModel::updateContent,
            onDeleteContent = homeViewModel::deleteContent,
            onContentSelected = { content ->
                practiceViewModel.selectContent(content)
                selectedItem = PRACTICE_INDEX
            },
            contents = homeState.contents,
            practiceState = practiceState,
            onPracticeAction = practiceViewModel::onAction,
            onBackFromPractice = {
                practiceViewModel.onAction(PracticeAction.Pause)
                selectedItem = HOME_INDEX
            },
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        )
    }

    homeState.importProgress?.let { progress ->
        MediaImportProgressDialog(progress)
    }
}

@Composable
private fun AppNavigationBar(
    selectedItem: Int,
    onItemSelected: (Int) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ) {
        navigationItems.forEachIndexed { index, item ->
            NavigationBarItem(
                selected = selectedItem == index,
                onClick = { onItemSelected(index) },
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

@Composable
private fun NavigationScreen(
    selectedItem: Int,
    selectedTheme: ThemeVariant,
    onThemeSelected: (ThemeVariant) -> Unit,
    onAddPractice: () -> Unit,
    onUpdateContent: (ListeningContent) -> Unit,
    onDeleteContent: (ListeningContent) -> Unit,
    onContentSelected: (ListeningContent) -> Unit,
    contents: List<ListeningContent>,
    practiceState: PracticeUiState,
    onPracticeAction: (PracticeAction) -> Unit,
    onBackFromPractice: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (selectedItem) {
        HOME_INDEX -> HomeScreen(
            contents = contents,
            loadedContentId = practiceState.content?.id,
            onAddPractice = onAddPractice,
            onUpdateContent = onUpdateContent,
            onDeleteContent = onDeleteContent,
            onContentSelected = onContentSelected,
            modifier = modifier
        )
        PRACTICE_INDEX -> PracticeScreen(
            state = practiceState,
            onAction = onPracticeAction,
            onBack = onBackFromPractice,
            modifier = modifier
        )
        SETTINGS_INDEX -> SettingsScreen(
            selectedTheme = selectedTheme,
            onThemeSelected = onThemeSelected,
            modifier = modifier
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PracticeListeningPreview() {
    PracticeListeningTheme {
        PracticeListeningApp()
    }
}

private const val HOME_INDEX = 0
private const val PRACTICE_INDEX = 1
private const val SETTINGS_INDEX = 2
