package com.nuitdeloups.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.nuitdeloups.Update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface State {
    data object Checking : State
    data object UpToDate : State
    data class Available(val version: Long) : State
    data class Downloading(val percent: Int) : State
    data class Failed(val message: String) : State
}

@Composable
fun UpdateButton() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<State?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val installed = remember { Update.installedVersion(context) }

    fun run(block: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch {
            try {
                block()
            } catch (e: java.io.IOException) {
                ensureActive()
                state = State.Failed("Impossible de joindre GitHub. Vérifiez la connexion.\n(${e.message})")
            }
        }
    }

    fun check() = run {
        state = State.Checking
        val latest = withContext(Dispatchers.IO) { Update.latestVersion() }
        state = if (latest > installed) State.Available(latest) else State.UpToDate
    }

    fun download() = run {
        state = State.Downloading(0)
        val apk = withContext(Dispatchers.IO) {
            Update.download(context) { percent ->
                ensureActive()
                state = State.Downloading(percent)
            }
        }
        state = null
        Update.install(context, apk)
    }

    TextButton(::check) { Text("🔄 Rechercher une mise à jour (version $installed)") }

    val current = state ?: return
    fun close() { job?.cancel(); state = null }
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text("Mise à jour", fontFamily = FontFamily.Serif) },
        text = {
            Text(
                when (current) {
                    State.Checking -> "Recherche sur GitHub…"
                    State.UpToDate -> "Vous avez déjà la dernière version."
                    is State.Available -> "La version ${current.version} est disponible. La télécharger et l'installer ?"
                    is State.Downloading -> "Téléchargement : ${current.percent} %"
                    is State.Failed -> current.message
                },
            )
        },
        confirmButton = {
            if (current is State.Available) TextButton(::download) { Text("Télécharger") }
            if (current is State.Failed) TextButton(::check) { Text("Réessayer") }
        },
        dismissButton = {
            TextButton(::close) { Text(if (current is State.Available) "Plus tard" else "Fermer") }
        },
    )
}
