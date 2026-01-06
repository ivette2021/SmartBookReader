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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val analyzer = remember { TextRecognitionAnalyzer() }
    val translator = remember { TranslatorManager() }
    // Estados para el Zoom
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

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
                TextButton(onClick = { showDialog = false }) { Text("Cerrar") }
            }
        )
    }

    Scaffold(
        bottomBar = {
            BottomAppBar {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = { galleryLauncher.launch("image/*") }, enabled = !isAnalyzing) {
                        Icon(Icons.Default.Image, contentDescription = "Cargar")
                    }
                    IconButton(onClick = {
                        imageBitmap?.let { currentBmp ->
                            scope.launch {
                                isAnalyzing = true
                                detectedWords = emptyList()
                                val rotated = ImageUtils.rotateBitmap(currentBmp, 90f)
                                imageBitmap = rotated
                                analyzeImage(rotated)
                            }
                        }
                    }, enabled = !isAnalyzing && imageBitmap != null) {
                        Icon(Icons.Default.RotateRight, contentDescription = "Rotar")
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (imageBitmap != null) {
                InteractiveImage(
                    bitmap = imageBitmap!!,
                    words = detectedWords,
                    onWordClicked = { word ->
                        selectedWord = word
                        // Reseteamos a "Cargando" visualmente
                        dictionaryResult = DictionaryResult("...", "Buscando...")
                        showDialog = true

                        // Pronunciar automáticamente al abrir (Opcional, si te gusta descomenta la linea de abajo)
                        // tts?.speak(word, TextToSpeech.QUEUE_FLUSH, null, null)

                        scope.launch {
                            // 1. Buscamos en la base de datos local
                            val result = DictionarySimulator.getDefinitionAsync(word)

                            // 2. Si la definición no está vacía, la traducimos al español
                            val spanishDefinition = translator.translate(result.definition)
                            // 3. Mostramos el resultado final
                            dictionaryResult = result.copy(definition = spanishDefinition)
                        }
                    }
                )
            } else {
                Text("Carga una imagen", color = Color.White)
            }

            if (isAnalyzing) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun InteractiveImage(
    bitmap: Bitmap,
    words: List<WordBoundingBox>,
    onWordClicked: (String) -> Unit
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewSize = it }
                .pointerInput(bitmap) {
                    detectTapGestures { tapOffset ->
                        if (viewSize.width == 0 || viewSize.height == 0) return@detectTapGestures

                        // 1. Matemáticas de escala (Fit)
                        val scaleX = viewSize.width.toFloat() / bitmap.width
                        val scaleY = viewSize.height.toFloat() / bitmap.height
                        val scale = min(scaleX, scaleY)

                        val renderedWidth = bitmap.width * scale
                        val renderedHeight = bitmap.height * scale
                        val offsetX = (viewSize.width - renderedWidth) / 2
                        val offsetY = (viewSize.height - renderedHeight) / 2

                        // 2. Detectar toque
                        val clickedWord = words.find { wordBox ->
                            val left = (wordBox.rect.left * scale) + offsetX
                            val top = (wordBox.rect.top * scale) + offsetY
                            val right = (wordBox.rect.right * scale) + offsetX
                            val bottom = (wordBox.rect.bottom * scale) + offsetY

                            tapOffset.x in left..right && tapOffset.y in top..bottom
                        }

                        clickedWord?.let { onWordClicked(it.text) }
                    }
                },
            contentScale = ContentScale.Fit
        )

        // Cajas rojas (Visualización de debug)
       /* Canvas(modifier = Modifier.fillMaxSize()) {
            if (viewSize.width == 0) return@Canvas

            val scaleX = viewSize.width.toFloat() / bitmap.width
            val scaleY = viewSize.height.toFloat() / bitmap.height
            val scale = min(scaleX, scaleY)

            val renderedWidth = bitmap.width * scale
            val renderedHeight = bitmap.height * scale
            val offsetX = (viewSize.width - renderedWidth) / 2
            val offsetY = (viewSize.height - renderedHeight) / 2

            words.forEach { word ->
                drawRect(
                    color = Color.Red.copy(alpha = 0.2f), // Un poco más transparente
                    topLeft = Offset(
                        x = (word.rect.left * scale) + offsetX,
                        y = (word.rect.top * scale) + offsetY
                    ),
                    size = Size(
                        width = word.rect.width() * scale,
                        height = word.rect.height() * scale
                    )
                )
            }
        }*/
    }
}