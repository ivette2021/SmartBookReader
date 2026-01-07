package com.ihiviko.smartbookreader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen() {
    val scope = rememberCoroutineScope()
    // 1. EL PROCESADOR MÁGICO (Android o iPad lo implementan)
    val processor = rememberPlatformProcessor()
    // 2. RECURSOS COMPARTIDOS (Room)
    val userHighlights by DictionarySimulator.repo.allHighlights.collectAsState(initial = emptyList())
    // --- ESTADOS DE LA UI ---
    var imageToShow by remember { mutableStateOf<ImageBitmap?>(null) }
    var rawImageRef by remember { mutableStateOf<Any?>(null) } // Referencia interna para el OCR
    var detectedWords by remember { mutableStateOf<List<WordBoundingBox>>(emptyList()) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    var selectedWord by remember { mutableStateOf("") }
    var dictionaryResult by remember { mutableStateOf(DictionaryResult("...", "Cargando...")) }

    // --- ZOOM ---
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // Función para analizar
    fun analyzeImage(image: Any) {
        scope.launch {
            isAnalyzing = true
            detectedWords = emptyList()
            delay(50)
            detectedWords = processor.analyzeImage(image)
            isAnalyzing = false
        }
    }
    //INICIALIZAMOS EL SELECTOR
    val imagePicker = rememberImagePicker { bitmap ->
        rawImageRef = bitmap // Guardamos la referencia para el OCR
        // Convertimos el bitmap de la plataforma a ImageBitmap para mostrarlo en Compose
        imageToShow = processor.toImageBitmap(bitmap)
        analyzeImage(bitmap) // Iniciamos el OCR
    }

    // --- DIÁLOGO DE TRADUCCIÓN ---
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(selectedWord.uppercase(), modifier = Modifier.weight(1f))
                    IconButton(onClick = { processor.speak(selectedWord) }) {
                        Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(dictionaryResult.translation, style = MaterialTheme.typography.titleLarge, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(dictionaryResult.definition, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cerrar") }
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End) {
                // Botón Cargar (Placeholder para Multiplataforma)
                FloatingActionButton(onClick = { imagePicker.pickImage() }) {
                    Icon(Icons.Default.Image, contentDescription = null)
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(Color.Black), contentAlignment = Alignment.Center) {
            imageToShow?.let { bitmap ->
                InteractiveImage(
                    bitmap = bitmap,
                    words = detectedWords,
                    highlights = userHighlights,
                    scale = scale,
                    offset = offset,
                    onTransform = { s, o -> scale = s; offset = o },
                    onWordClicked = { word ->
                        selectedWord = word
                        dictionaryResult = DictionaryResult("...", "Buscando...")
                        showDialog = true
                        scope.launch {
                            val result = DictionarySimulator.getDefinitionAsync(word)
                            val spanishDef = processor.translate(result.definition)
                            dictionaryResult = result.copy(definition = "${result.definition}\n\n---\n\n$spanishDef")
                        }
                    }
                )
            } ?: Text("Carga una imagen", color = Color.White)

            if (isAnalyzing) CircularProgressIndicator()
        }
    }
}

@Composable
fun InteractiveImage(
    bitmap: ImageBitmap,
    words: List<WordBoundingBox>,
    highlights: List<HighlightEntity>,
    scale: Float,
    offset: Offset,
    onTransform: (Float, Offset) -> Unit,
    onWordClicked: (String) -> Unit
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val state = rememberTransformableState { zoomChange, offsetChange, _ ->
        onTransform((scale * zoomChange).coerceIn(1f, 5f), offset + offsetChange)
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
            bitmap = bitmap,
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