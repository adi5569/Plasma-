package plasm.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PlasmTheme { App() } }
    }
}

@Composable
private fun PlasmTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(LocalContext.current)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(LocalContext.current)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun App(vm: PlayerViewModel = viewModel()) {
    var nowPlaying by rememberSaveable { mutableStateOf(false) }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { ask.launch(permission) }

    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding()) {
            if (nowPlaying && vm.current != null) {
                BackHandler { nowPlaying = false }
                NowPlayingScreen(vm) { nowPlaying = false }
            } else {
                SearchScreen(vm) { nowPlaying = true }
            }
        }
    }
}

@Composable
private fun SearchScreen(vm: PlayerViewModel, openPlayer: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var addAddon by rememberSaveable { mutableStateOf(false) }
    var addonUrl by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Caută piese sau artiști") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        TextButton(onClick = { addAddon = true }, Modifier.padding(horizontal = 8.dp)) { Text("Adaugă addon") }
        if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.message?.let { Text(it, Modifier.padding(horizontal = 16.dp)) }
        LazyColumn(Modifier.weight(1f)) {
            items(vm.songs) { song ->
                ListItem(
                    headlineContent = { Text(song.title) },
                    supportingContent = {
                        val where = song.versions.map { vm.sourceNames[it.sourceId] ?: it.sourceId }.distinct()
                        Text(listOf(song.artist, where.joinToString()).filter { it.isNotBlank() }.joinToString(" · "))
                    },
                    modifier = Modifier.clickable { vm.play(song); openPlayer() },
                )
            }
        }
        vm.current?.let { song ->
            ListItem(
                headlineContent = { Text(song.title) },
                supportingContent = { Text(song.artist) },
                trailingContent = { TextButton(onClick = vm::togglePlay) { Text(if (vm.playing) "Pauză" else "Redă") } },
                tonalElevation = 3.dp,
                modifier = Modifier.clickable(onClick = openPlayer),
            )
        }
    }

    if (addAddon) AlertDialog(
        onDismissRequest = { addAddon = false },
        title = { Text("Adaugă addon") },
        text = {
            OutlinedTextField(addonUrl, { addonUrl = it }, label = { Text("URL manifest.json") }, singleLine = true)
        },
        confirmButton = {
            TextButton(onClick = { vm.addAddon(addonUrl); addAddon = false; addonUrl = "" }) { Text("Instalează") }
        },
        dismissButton = { TextButton(onClick = { addAddon = false }) { Text("Renunță") } },
    )
}

@Composable
private fun NowPlayingScreen(vm: PlayerViewModel, close: () -> Unit) {
    val song = vm.current ?: return
    var dragging by remember { mutableStateOf<Float?>(null) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TextButton(onClick = close, Modifier.align(Alignment.Start)) { Text("Înapoi") }
        Spacer(Modifier.weight(1f))
        Text(song.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(song.artist, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(32.dp))
        Slider(
            value = dragging ?: vm.positionMs.toFloat(),
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { vm.seek(it.toLong()) }; dragging = null },
            valueRange = 0f..vm.durationMs.coerceAtLeast(1).toFloat(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time(vm.positionMs))
            Text(time(vm.durationMs))
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = vm::togglePlay) { Text(if (vm.playing) "Pauză" else "Redă") }
        Spacer(Modifier.weight(1f))
        Text("Sursa", style = MaterialTheme.typography.labelLarge)
        for (id in song.versions.map { it.sourceId }.distinct()) {
            FilterChip(
                selected = id == vm.currentSource,
                onClick = { vm.play(song, id) },
                label = { Text(vm.sourceNames[id] ?: id) },
            )
        }
        vm.message?.let { Text(it) }
    }
}

private fun time(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)
