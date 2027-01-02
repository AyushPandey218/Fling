package com.fling.app

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*

private val Mint = Color(0xFF55E6BF)
private val Carbon = Color(0xFF0B0E10)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Carbon)) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    Workspace(this@MainActivity)
                }
            }
        }
    }
}

class WorkspaceModel : ViewModel() {
    var selection by mutableStateOf(Selection(emptyList()))
        private set
    var status by mutableIntStateOf(0)
        private set
    private var lookup: Job? = null
    private var selectedUris = emptyList<Uri>()

    fun reset() {
        lookup?.cancel()
        selectedUris = emptyList()
        selection = Selection(emptyList())
        status = 0
    }

    fun choose(resolver: ContentResolver, files: List<Uri>) {
        if (files.isEmpty()) return // Cancelling the picker preserves the selection.
        reset()
        status = R.string.loading
        lookup = viewModelScope.launch {
            try {
                val names = withContext(Dispatchers.IO) {
                    files.map { uri ->
                        ensureActive()
                        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor ->
                                check(cursor.moveToFirst())
                                displayName(cursor.getString(0))
                            } ?: error("Provider returned no metadata")
                    }
                }
                selectedUris = files
                selection = Selection(names)
                status = 0
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                ensureActive()
                status = R.string.unavailable
            }
        }
    }
}

@Composable
private fun Workspace(activity: ComponentActivity, model: WorkspaceModel = viewModel()) {
    var nearby by remember { mutableStateOf(false) }
    if (nearby) Nearby(activity) { nearby = false }
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) {
        model.choose(resolver, it)
    }
    val selected = model.selection.names.isNotEmpty()
    val choose = { picker.launch(arrayOf("*/*")) }

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 22.dp.toPx()
            for (x in 0..(size.width / step).toInt()) {
                for (y in 0..(size.height / step).toInt()) {
                    drawCircle(Mint.copy(alpha = 0.14f), 0.8.dp.toPx(), Offset(x * step, y * step))
                }
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.snap), null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { nearby = true }) { Text("Nearby devices") }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = choose, shape = CircleShape,
                modifier = Modifier.padding(top = 32.dp).size(196.dp).border(1.dp, Mint, CircleShape)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (selected) model.selection.names.size.toString() else "+",
                        style = MaterialTheme.typography.displayMedium)
                    Text(stringResource(if (selected) R.string.change else R.string.choose))
                }
            }
            Spacer(Modifier.height(24.dp))
            if (selected) {
                Text(model.selection.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = model::reset) { Text(stringResource(R.string.clear)) }
            }
            if (model.status != 0) Text(stringResource(model.status))
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.pending), color = Color.LightGray,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 32.dp))
        }
    }
}
