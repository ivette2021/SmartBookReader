package com.ihiviko.smartbookreader

import DictionaryResult
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.min
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.collectAsState // IMPORTANTE para el Flow
import androidx.compose.material.icons.filled.Delete // Usaremos este en vez de EditOff
import androidx.compose.material.icons.filled.EditOff


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userHighlights by DictionarySimulator.repo.allHighlights.collectAsState(initial = emptyList())
    val analyzer = remember { TextRecognitionAnalyzer() }
    val translator = remember { TranslatorManager() }
    // Estados para el Zoom
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var isTranslatingDef by remember { mutableStateOf(false) } // Para el delay de traducción

    // --- CONFIGURACIÓN DE AUDIO (TTS) ---
    var tts: TextToSpeech? by remember { mutableStateOf(null) }

    // Inicializamos el TTS una sola vez al entrar a la pantalla
    LaunchedEffect(Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US // Configurado para hablar en INGLÉS
            }
        }
    }
    // ESTADO
    var imageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var detectedWords by remember { mutableStateOf<List<WordBoundingBox>>(emptyList()) }
    var isAnalyzing by remember { mutableStateOf(false) } // Nuevo: Control de carga

    var showDialog by remember { mutableStateOf(false) }
    var selectedWord by remember { mutableStateOf("") }
    var dictionaryResult by remember {
        mutableStateOf(DictionaryResult("...", "Cargando..."))
    }

    // Lógica centralizada de procesamiento
    fun analyzeImage(bitmap: Bitmap) {
        scope.launch {
            isAnalyzing = true
            detectedWords = emptyList() // 1. Limpiamos cajas viejas para evitar el bug visual
            // Pequeño delay artificial para dar tiempo a la UI de refrescarse (opcional pero ayuda)
            delay(50)
            detectedWords = analyzer.analyze(bitmap)
            isAnalyzing = false
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                isAnalyzing = true
                val bitmap = ImageUtils.loadRotatedBitmap(context, it)
                if (bitmap != null) {
                    imageBitmap = bitmap
                    analyzeImage(bitmap)
                } else {
                    isAnalyzing = false
                }
            }
        }
    }

    // --- DIÁLOGO CON DEFINICIÓN ---
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = {
                // Fila para el título y el parlante
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedWord.uppercase(),
                        modifier = Modifier.weight(1f)
                    )
                    // Botón de Audio
                    IconButton(onClick = {
                        // Leer la palabra en inglés
                        tts?.speak(selectedWord, TextToSpeech.QUEUE_FLUSH, null, null)
                    }) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = "Escuchar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            text = {
                Column {
                    // Traducción corta (Cursiva)
                    Text(
                        text = dictionaryResult.translation.ifBlank {
                            // Salvavidas para palabras comunes si la DB falla
                            when(selectedWord.lowercase()) {
                                "and" -> "y"
                                "but" -> "pero"
                                "with" -> "con"
                                else -> "Sin traducción"
                            }
                        },
                        style = MaterialTheme.typography.titleLarge, // Más grande
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    // 2. DETECCIÓN DE TIPOS (Colores distintivos)
                    // Buscamos palabras entre paréntesis al principio de la definición
                    // 2. CHIPS INTELIGENTES (Tags y Tiempos Verbales)
                    val rawDef = dictionaryResult.definition

                    // Extraemos la nota de tiempo verbal que pusimos en el Repo [PASADO]
                    val timeTag = Regex("\\[(.*?)\\]").find(rawDef)?.groupValues?.get(1)

                    // Extraemos las etiquetas de la DB (verb, noun, etc)
                    val dbTags = Regex("\\((.*?)\\)").findAll(rawDef)
                        .map { it.groupValues[1].lowercase().trim() }
                        .filter { it.length > 2 && it != "más tarde" }
                        .distinct().toList()

                    if (timeTag != null || dbTags.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Etiqueta de TIEMPO VERBAL (Amarillo llamativo)
                            timeTag?.let {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = Color(0xFFFFEB3B) // Amarillo para Pasado/Gerundio
                                ) {
                                    Text(
                                        text = it,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Black,
                                        color = Color.Black
                                    )
                                }
                            }

                            // Resto de etiquetas normales
                            dbTags.forEach { tag ->
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = tag.uppercase(),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // 3. DEFINICIÓN LIMPIA (Elimina saltos de línea y huecos)
                    val cleanDefinition = rawDef
                        .replace(Regex("\\[.*?\\]"), "") // Quita la nota de tiempo verbal
                        .replace(Regex("\\(.*?\\)"), "") // Quita paréntesis
                        .replace("\n", " ")              // Quita saltos de línea físicos
                        .replace(Regex("\\s+"), " ")      // Colapsa múltiples espacios en uno
                        .trim()

                    if (cleanDefinition.isNotBlank()) {
                        Box(modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                            Text(
                                text = cleanDefinition,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp // Mejor legibilidad
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    // Botón para destacar
                    val isAlreadyHighlighted = userHighlights.any { it.word == selectedWord.lowercase().trim() }
                    IconButton(onClick = {
                        scope.launch {
                            if (isAlreadyHighlighted) {
                                DictionarySimulator.repo.removeHighlight(selectedWord)
                            } else {
                                DictionarySimulator.repo.saveHighlight(selectedWord, "Importante")
                            }
                        }
                    }) {
                        Icon(
                            imageVector = if (isAlreadyHighlighted) Icons.Default.EditOff else Icons.Default.Edit,
                            contentDescription = "Destacar",
                            tint = if (isAlreadyHighlighted) Color.Gray else Color(0xFFFFC107)
                        )
                    }
                    TextButton(onClick = { showDialog = false }) { Text("Cerrar") }
                }
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End) {
                SmallFloatingActionButton(
                    onClick = {
                        imageBitmap?.let {
                            val rotated = ImageUtils.rotateBitmap(it, 90f)
                            imageBitmap = rotated
                            analyzeImage(rotated)
                        }
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                ) { Icon(Icons.Default.RotateRight, contentDescription = null) }

                FloatingActionButton(onClick = { galleryLauncher.launch("image/*") }) {
                    Icon(Icons.Default.Image, contentDescription = null)
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(Color.Black), contentAlignment = Alignment.Center) {
            if (imageBitmap != null) {
                InteractiveImage(
                    bitmap = imageBitmap!!,
                    words = detectedWords,
                    highlights = userHighlights,
                    onWordClicked = { word ->
                        selectedWord = word
                        dictionaryResult = DictionaryResult("...", "Buscando...")
                        showDialog = true
                        scope.launch {
                            val result = DictionarySimulator.getDefinitionAsync(word)
                            dictionaryResult = result
                            val spanishDef = translator.translate(result.definition)
                            dictionaryResult = result.copy(definition = "${result.definition}\n\n---\n\n$spanishDef")
                        }
                    }
                )
            } else {
                Text("Carga una imagen", color = Color.White)
            }
            if (isAnalyzing) CircularProgressIndicator()
        }
    }
}

@Composable
fun InteractiveImage(
    bitmap: Bitmap,
    words: List<WordBoundingBox>,
    highlights: List<HighlightEntity>,
    onWordClicked: (String) -> Unit
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val state = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset += offsetChange
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .transformable(state = state)
            .pointerInput(bitmap) {
                detectTapGestures { tapOffset ->
                    if (viewSize.width == 0) return@detectTapGestures

                    val adjX = (tapOffset.x - offset.x) / scale
                    val adjY = (tapOffset.y - offset.y) / scale

                    val bScale = min(viewSize.width.toFloat() / bitmap.width, viewSize.height.toFloat() / bitmap.height)
                    val oX = (viewSize.width - (bitmap.width * bScale)) / 2
                    val oY = (viewSize.height - (bitmap.height * bScale)) / 2

                    val clicked = words.find {
                        val left = (it.rect.left * bScale) + oX
                        val top = (it.rect.top * bScale) + oY
                        val right = (it.rect.right * bScale) + oX
                        val bottom = (it.rect.bottom * bScale) + oY
                        adjX in left..right && adjY in top..bottom
                    }
                    clicked?.let { onWordClicked(it.text) }
                }
            }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().onSizeChanged { viewSize = it }
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            contentScale = ContentScale.Fit
        )

        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)) {
            if (viewSize.width == 0) return@Canvas
            val bScale = min(size.width / bitmap.width, size.height / bitmap.height)
            val oX = (size.width - (bitmap.width * bScale)) / 2
            val oY = (size.height - (bitmap.height * bScale)) / 2

            words.forEach { wordBox ->
                val isHighlighted = highlights.any { it.word == wordBox.text.lowercase() }
                if (isHighlighted) {
                    drawRect(
                        color = Color.Yellow.copy(alpha = 0.3f),
                        topLeft = Offset((wordBox.rect.left * bScale) + oX, (wordBox.rect.top * bScale) + oY),
                        size = Size(wordBox.rect.width() * bScale, wordBox.rect.height() * bScale)
                    )
                }
            }
        }
    }
}