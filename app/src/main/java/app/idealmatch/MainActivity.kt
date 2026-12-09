package app.idealmatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IdealTheme {
                AppRoot()
            }
        }
    }
}

@Composable
fun IdealTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFF4D8D),
            secondary = Color(0xFFB388FF),
            background = Color(0xFF0F0F14),
            surface = Color(0xFF17171F),
        ),
        content = content,
    )
}

@Composable
fun AppRoot(vm: MainVm = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                    label = { Text("Лента") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                    label = { Text("Идеал") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    label = { Text("Источники") },
                )
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> FeedScreen(vm)
                1 -> IdealScreen(vm)
                else -> SourcesScreen(vm)
            }
        }
    }
}

// ---------------------------------------------------------------- Лента

@Composable
fun FeedScreen(vm: MainVm) {
    val p = vm.current
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Нравится: ${vm.likeCount}  ·  Не нравится: ${vm.dislikeCount}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.Gray,
        )
        vm.message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (p == null) {
                val text = if (vm.photos.isEmpty()) {
                    if (vm.busy) "Загружаю фото…"
                    else "Пока нет фото.\nОткрой «Источники», вставь бесплатный ключ Pexels — и лента наполнится живыми фото."
                } else {
                    "Фото закончились.\nДобавь ещё в «Источниках» — или загляни во вкладку «Идеал»."
                }
                Text(
                    text,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                key(p.id) {
                    SwipeCard(photo = p, onSwipe = { like -> vm.swipe(like) }, onBroken = { why -> vm.reportBroken(p, why) })
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            FilledIconButton(
                onClick = { vm.swipe(false) },
                enabled = p != null,
                modifier = Modifier.size(68.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF3A3A48)),
            ) { Icon(Icons.Filled.Close, contentDescription = "Не нравится", modifier = Modifier.size(34.dp)) }
            FilledIconButton(
                onClick = { vm.swipe(true) },
                enabled = p != null,
                modifier = Modifier.size(68.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFFF4D8D)),
            ) { Icon(Icons.Filled.Favorite, contentDescription = "Нравится", modifier = Modifier.size(34.dp)) }
        }
    }
}

@Composable
fun SwipeCard(photo: Photo, onSwipe: (Boolean) -> Unit, onBroken: (String?) -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val threshold = 260f
    val progress = (x.value / threshold).coerceIn(-1f, 1f)

    Card(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(x.value.roundToInt(), 0) }
            .graphicsLayer { rotationZ = x.value / 30f }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(x.value) > threshold) {
                                val like = x.value > 0
                                x.animateTo(if (like) 1400f else -1400f, tween(180))
                                onSwipe(like)
                            } else {
                                x.animateTo(0f, spring())
                            }
                        }
                    },
                    onDragCancel = { scope.launch { x.animateTo(0f, spring()) } },
                ) { change, drag ->
                    change.consume()
                    scope.launch { x.snapTo(x.value + drag.x) }
                }
            },
        shape = RoundedCornerShape(28.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = photo.url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { st -> onBroken(st.result.throwable.message) },
            )
            if (progress > 0.05f) {
                Text(
                    "НРАВИТСЯ",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(24.dp)
                        .graphicsLayer { alpha = progress }
                        .background(Color(0xFF4CAF50), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                )
            }
            if (progress < -0.05f) {
                Text(
                    "НЕТ",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(24.dp)
                        .graphicsLayer { alpha = -progress }
                        .background(Color(0xFFE53935), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Идеал

@Composable
fun IdealScreen(vm: MainVm) {
    val r = vm.ranking
    val need = max(0, 5 - vm.labels.size)
    if (need > 0 || r.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (need > 0) "Оцени ещё $need фото в ленте — и я пойму твой вкус."
                else "Разбираю фото… загляни через минуту.",
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        return
    }
    val top = r.first().second
    fun pct(s: Float): Int = if (top > 0.0001f) (s / top * 100f).coerceIn(0f, 100f).roundToInt() else 0

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Column {
                Text("Твоя идеальная", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Box {
                    AsyncImage(
                        model = r.first().first.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(24.dp)),
                    )
                    Text(
                        "${pct(r.first().second)}% твой типаж" + if (vm.labels[r.first().first.id] == true) " · ❤" else "",
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                            .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        color = Color.White,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Дальше по убыванию", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(r.drop(1), key = { it.first.id }) { pair ->
            Box {
                AsyncImage(
                    model = pair.first.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(16.dp)),
                )
                Text(
                    "${pct(pair.second)}%" + if (vm.labels[pair.first.id] == true) " ❤" else "",
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Источники

@Composable
fun SourcesScreen(vm: MainVm) {
    var board by rememberSaveable { mutableStateOf("") }
    var links by rememberSaveable { mutableStateOf("") }
    var pexKey by rememberSaveable { mutableStateOf(vm.pexelsKey) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.addLocal(uris)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Источники фото", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "В базе: ${vm.photos.size} · оценено: ${vm.labels.size} · разобрано: ${vm.embeddedCount}\n" +
                if (vm.usingModel) "Режим: нейросеть на телефоне (точный)" else "Режим: простой по цветам (нет сети для загрузки модели)",
            color = Color.Gray,
        )

        Text(
            "Живые фото берутся из Pexels — бесплатного стока настоящих фотографий. Ключ получить за пару минут: pexels.com/api → Join → скопируй API key.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
        )
        OutlinedTextField(
            value = pexKey,
            onValueChange = { pexKey = it },
            label = { Text("API-ключ Pexels") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { vm.saveKey(pexKey); vm.loadMore() },
            enabled = !vm.busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (vm.pexelsKey.isBlank()) "Сохранить ключ и загрузить фото" else "Подгрузить ещё живых фото")
        }

        OutlinedTextField(
            value = board,
            onValueChange = { board = it },
            label = { Text("Публичная доска Pinterest") },
            placeholder = { Text("pinterest.com/имя/доска") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.addPinterest(board) }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Добавить доску")
        }

        OutlinedTextField(
            value = links,
            onValueChange = { links = it },
            label = { Text("Прямые ссылки на фото (по одной в строке)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.addLinks(links); links = "" }, modifier = Modifier.fillMaxWidth()) {
            Text("Добавить ссылки")
        }

        OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Выбрать из галереи телефона")
        }

        vm.message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { vm.resetLabels() }, modifier = Modifier.fillMaxWidth()) {
            Text("Сбросить мои оценки")
        }
        OutlinedButton(onClick = { vm.clearAll() }, modifier = Modifier.fillMaxWidth()) {
            Text("Удалить все фото и оценки")
        }
    }
}
