package com.example.practicelistening

import android.app.Application
import android.os.Bundle
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.DialogProperties
import com.example.practicelistening.ui.screens.PracticeScreen
import com.example.practicelistening.ui.screens.SettingsScreen
import com.example.practicelistening.ui.theme.PracticeListeningTheme
import com.example.practicelistening.ui.theme.AppSpacing
import com.example.practicelistening.ui.theme.ThemeVariant
import com.example.practicelistening.data.local.AppDatabaseProvider
import com.example.practicelistening.data.local.ListeningContentEntity
import com.example.practicelistening.data.local.SentenceEntity
import com.example.practicelistening.data.local.MediaFileImporter
import com.example.practicelistening.data.local.MediaImportProgress
import com.example.practicelistening.data.local.MediaImportStage
import com.example.practicelistening.data.local.ContentLevel
import com.example.practicelistening.data.local.contentLevelFromValue
import com.example.practicelistening.data.repository.PracticeRepository
import com.example.practicelistening.ui.practice.PracticeAction
import com.example.practicelistening.ui.practice.PracticeUiState
import com.example.practicelistening.ui.practice.PracticeViewModel
import com.example.practicelistening.ui.practice.PracticeViewModelFactory
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class NavigationItem(
    val label: String,
    val icon: ImageVector
)

private val navigationItems = listOf(
    NavigationItem("Inicio", Icons.Default.Home),
    NavigationItem("Practicar", Icons.Default.PlayArrow),
    NavigationItem("Ajustes", Icons.Default.Settings)
)

private val cardColors = listOf(
    Color(0xFFE3F2FD),
    Color(0xFFE8F5E9),
    Color(0xFFFFF3E0),
    Color(0xFFF3E5F5),
    Color(0xFFFFEBEE)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).show(
            WindowInsetsCompat.Type.statusBars()
        )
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
    val context = LocalContext.current
    val database = remember { AppDatabaseProvider.getInstance(context) }
    val contents = database.listeningContentDao()
        .observeAll()
        .collectAsState(initial = emptyList())
    val practiceRepository = remember(database) {
        PracticeRepository(database.listeningContentDao())
    }
    val practiceViewModelFactory = remember(practiceRepository) {
        PracticeViewModelFactory(
            application = context.applicationContext as Application,
            repository = practiceRepository
        )
    }
    val practiceViewModel: PracticeViewModel = viewModel(
        factory = practiceViewModelFactory
    )
    val practiceState by practiceViewModel.uiState.collectAsState()
    var mediaImportProgress by remember { mutableStateOf<MediaImportProgress?>(null) }

    LaunchedEffect(Unit) {
        database.listeningContentDao().getAll().forEach { content ->
            val normalizedTitle = content.title
                .substringBeforeLast('.', content.title)
                .ifBlank { content.title }
            if (normalizedTitle != content.title) {
                database.listeningContentDao().updateContent(
                    content.copy(title = normalizedTitle)
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val dao = database.listeningContentDao()
            dao.getAll().forEach { content ->
                if (dao.getSentences(content.id).isEmpty()) {
                    val durationMs = content.durationMs.takeIf { it > 0L }
                        ?: MediaFileImporter.getDurationMs(
                            context,
                            Uri.parse(content.mediaUri)
                        )
                    if (durationMs != content.durationMs) {
                        dao.updateContent(content.copy(durationMs = durationMs))
                    }
                    dao.insertSentence(
                        SentenceEntity(
                            contentId = content.id,
                            originalText = "",
                            translatedText = "",
                            startTimeMs = 0L,
                            endTimeMs = durationMs,
                            position = 0
                        )
                    )
                }
            }
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult

        coroutineScope.launch {
            runCatching {
                MediaFileImporter.import(
                    context = context,
                    uri = uri,
                    dao = database.listeningContentDao(),
                    onProgress = { progress -> mediaImportProgress = progress }
                )
            }.onSuccess {
                mediaImportProgress = null
                Toast.makeText(context, "Archivo agregado", Toast.LENGTH_SHORT).show()
            }.onFailure { error ->
                mediaImportProgress = null
                Toast.makeText(
                    context,
                    error.message ?: "No se pudo agregar el archivo",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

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
                        onClick = {
                            if (selectedItem == 1 && index != 1) {
                                practiceViewModel.onAction(PracticeAction.Pause)
                            }
                            selectedItem = index
                        },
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
            onAddPractice = {
                filePicker.launch(arrayOf("audio/*", "video/*"))
            },
            onUpdateContent = { updatedContent ->
                coroutineScope.launch {
                    database.listeningContentDao().updateContent(updatedContent)
                }
            },
            onDeleteContent = { content ->
                coroutineScope.launch {
                    database.listeningContentDao().deleteContent(content)
                    MediaFileImporter.deleteCopiedFiles(
                        context = context,
                        mediaUri = content.mediaUri,
                        waveformUri = content.waveformUri
                    )
                }
            },
            onContentSelected = { content ->
                practiceViewModel.selectContent(content)
                selectedItem = 1
            },
            contents = contents.value,
            practiceState = practiceState,
            onPracticeAction = practiceViewModel::onAction,
            onBackFromPractice = {
                practiceViewModel.onAction(PracticeAction.Pause)
                selectedItem = 0
            },
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        )
    }

    mediaImportProgress?.let { progress ->
        MediaImportProgressDialog(progress)
    }
}

@Composable
private fun MediaImportProgressDialog(progress: MediaImportProgress) {
    val processingProgress = progress.progress?.coerceIn(0f, 1f)
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = { Text("Preparando práctica") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sectionGap)
            ) {
                Text(
                    text = when (progress.stage) {
                        MediaImportStage.Copying -> "Copiando archivo…"
                        MediaImportStage.ProcessingWaveform -> {
                            "Procesando onda de sonido…"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (processingProgress == null) {
                    CircularProgressIndicator()
                } else {
                    LinearProgressIndicator(
                        progress = { processingProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${(processingProgress * 100).toInt()} %")
                }
                Text(
                    text = "No cierres la aplicación hasta que termine.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun NavigationScreen(
    selectedItem: Int,
    selectedTheme: ThemeVariant,
    onThemeSelected: (ThemeVariant) -> Unit,
    onAddPractice: () -> Unit,
    onUpdateContent: (ListeningContentEntity) -> Unit,
    onDeleteContent: (ListeningContentEntity) -> Unit,
    onContentSelected: (ListeningContentEntity) -> Unit,
    contents: List<ListeningContentEntity>,
    practiceState: PracticeUiState,
    onPracticeAction: (PracticeAction) -> Unit,
    onBackFromPractice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titles = listOf("Inicio", "Practicar", "Ajustes")
    val descriptions = listOf(
        "Continúa con tu próxima práctica de listening.",
        "Elige un ejercicio para entrenar tu comprensión auditiva.",
        "Configura tu nivel, objetivos y preferencias."
    )

    if (selectedItem == 0) {
        HomeScreen(
            onAddPractice = onAddPractice,
            onUpdateContent = onUpdateContent,
            onDeleteContent = onDeleteContent,
            onContentSelected = onContentSelected,
            contents = contents,
            modifier = modifier
        )
    } else if (selectedItem == 1) {
        PracticeScreen(
            state = practiceState,
            onAction = onPracticeAction,
            onBack = onBackFromPractice,
            modifier = modifier
        )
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
                .padding(AppSpacing.screenContent),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = titles[selectedItem],
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = descriptions[selectedItem],
                modifier = Modifier.padding(top = AppSpacing.cardContent),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun HomeScreen(
    onAddPractice: () -> Unit,
    onUpdateContent: (ListeningContentEntity) -> Unit,
    onDeleteContent: (ListeningContentEntity) -> Unit,
    onContentSelected: (ListeningContentEntity) -> Unit,
    contents: List<ListeningContentEntity>,
    modifier: Modifier = Modifier
) {
    var contentToEdit by remember { mutableStateOf<ListeningContentEntity?>(null) }
    var contentToDelete by remember { mutableStateOf<ListeningContentEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Mis prácticas",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.screenContent,
                    vertical = AppSpacing.itemGap
                ),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        IconButton(onClick = onAddPractice) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Añadir práctica"
            )
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                horizontal = AppSpacing.surfaceEdge,
                vertical = AppSpacing.compact
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)
        ) {
            itemsIndexed(contents) { index, content ->
                PracticeCard(
                    title = content.title,
                    description = content.mediaType,
                    color = cardColors[index % cardColors.size],
                    level = content.level,
                    onEdit = { contentToEdit = content },
                    onDelete = { contentToDelete = content },
                    onClick = { onContentSelected(content) }
                )
            }
        }
    }

    contentToEdit?.let { content ->
        EditContentDialog(
            content = content,
            onDismiss = { contentToEdit = null },
            onSave = { updatedContent ->
                onUpdateContent(updatedContent)
                contentToEdit = null
            }
        )
    }
    contentToDelete?.let { content ->
        DeleteContentDialog(
            content = content,
            onDismiss = { contentToDelete = null },
            onConfirm = {
                onDeleteContent(content)
                contentToDelete = null
            }
        )
    }
}

@Composable
private fun PracticeCard(
    title: String,
    description: String,
    color: Color,
    level: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = color,
            contentColor = Color(0xFF1C1B1F)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.cardContent,
                    top = AppSpacing.itemGap,
                    bottom = AppSpacing.itemGap
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.padding(top = AppSpacing.compact),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.compact))
                    LevelBadge(level = level)
                }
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
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Borrar") },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LevelBadge(level: String?) {
    if (level.isNullOrBlank()) return

    val contentLevel = contentLevelFromValue(level)
    val badgeColor = when (contentLevel) {
        ContentLevel.EASY -> Color(0xFF2E7D32)
        ContentLevel.INTERMEDIATE -> Color(0xFFEF6C00)
        ContentLevel.HARD -> Color(0xFFC62828)
    }

    androidx.compose.material3.Surface(
        color = badgeColor,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        contentColor = Color.White
    ) {
        Text(
            text = contentLevel.label,
            modifier = Modifier.padding(
                horizontal = AppSpacing.itemGap,
                vertical = AppSpacing.compact
            ),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun DeleteContentDialog(
    content: ListeningContentEntity,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eliminar contenido") },
        text = {
            Text(
                "¿Quieres eliminar permanentemente \"${content.title}\"? " +
                    "También se borrarán sus oraciones y el archivo guardado."
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color(0xFFC62828)
                )
            ) {
                Text("Borrar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color(0xFF2E7D32)
                )
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun EditContentDialog(
    content: ListeningContentEntity,
    onDismiss: () -> Unit,
    onSave: (ListeningContentEntity) -> Unit
) {
    var editedTitle by remember(content.id) { mutableStateOf(content.title) }
    var selectedLevel by remember(content.id) {
        mutableStateOf(content.level?.let(::contentLevelFromValue))
    }
    var levelMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar contenido") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap)) {
                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it },
                    label = { Text("Título") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = content.mediaType,
                    onValueChange = {},
                    label = { Text("Tipo") },
                    readOnly = true,
                    singleLine = true
                )
                Box {
                    OutlinedButton(onClick = { levelMenuExpanded = true }) {
                        Text("Nivel: ${selectedLevel?.label ?: "Sin nivel"}")
                    }
                    DropdownMenu(
                        expanded = levelMenuExpanded,
                        onDismissRequest = { levelMenuExpanded = false }
                    ) {
                        ContentLevel.entries.forEach { level ->
                            DropdownMenuItem(
                                text = { Text(level.label) },
                                onClick = {
                                    selectedLevel = level
                                    levelMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = content.mediaUri,
                    onValueChange = {},
                    label = { Text("Ubicación") },
                    readOnly = true,
                    singleLine = true
                )
                OutlinedTextField(
                    value = formatDuration(content.durationMs),
                    onValueChange = {},
                    label = { Text("Duración") },
                    readOnly = true,
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val title = editedTitle.trim()
                    if (title.isNotEmpty()) {
                        onSave(content.copy(title = title, level = selectedLevel?.name))
                    }
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color(0xFF2E7D32)
                )
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color(0xFFC62828)
                )
            ) {
                Text("Descartar")
            }
        }
    )
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@Preview(showBackground = true)
@Composable
fun PracticeListeningPreview() {
    PracticeListeningTheme {
        PracticeListeningApp()
    }
}
