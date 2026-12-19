package ch.max.exampdfsearch

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ch.max.exampdfsearch.platform.PickKind
import ch.max.exampdfsearch.platform.PlatformUi

/** The system file picker, links, the network state and the back gesture on the tablet. */
class AndroidPlatformUi(context: Context) : PlatformUi {
    private val context = context.applicationContext

    @Composable
    override fun rememberPicker(kind: PickKind, onPicked: (List<String>) -> Unit): () -> Unit = when (kind) {
        PickKind.FOLDER -> {
            val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> onPicked(listOfNotNull(uri?.toString())) }
            val open: () -> Unit = { l.launch(null) }
            open
        }
        PickKind.PDF_FILES -> {
            val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> onPicked(uris.map { it.toString() }) }
            val open: () -> Unit = { l.launch(arrayOf("application/pdf")) }
            open
        }
        else -> {
            val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> onPicked(listOfNotNull(uri?.toString())) }
            val types = when (kind) {
                PickKind.ZIP -> arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                PickKind.TEXT -> arrayOf("text/*")
                else -> arrayOf("*/*")
            }
            val open: () -> Unit = { l.launch(types) }
            open
        }
    }

    @Composable
    override fun rememberSaveAs(suggestedName: String, onChosen: (String) -> Unit): () -> Unit {
        val l = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> if (uri != null) onChosen(uri.toString()) }
        return { l.launch(suggestedName) }
    }

    override fun readText(ref: String, maxBytes: Int): String? = runCatching {
        context.contentResolver.openInputStream(Uri.parse(ref))?.use { it.readNBytes(maxBytes).toString(Charsets.UTF_8) }
    }.getOrNull()

    override fun writeText(ref: String, text: String) {
        context.contentResolver.openOutputStream(Uri.parse(ref))?.bufferedWriter()?.use { it.write(text) }
    }

    override fun openUrl(url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** True while the tablet has a network with internet (S7: the Wikipedia link is off in flight mode). */
    @Composable
    override fun isOnline(): Boolean {
        val context = LocalContext.current
        var online by remember { mutableStateOf(isOnline(context)) }
        DisposableEffect(Unit) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val callback = object : ConnectivityManager.NetworkCallback() {
                // The callback says what the default network can do. Asking the system again is too early when it is lost.
                override fun onLost(network: Network) { online = false }
                override fun onUnavailable() { online = false }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            }
            quietly { manager.registerDefaultNetworkCallback(callback) }
            onDispose { quietly { manager.unregisterNetworkCallback(callback) } }
        }
        return online
    }

    private fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    @Composable
    override fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
        androidx.activity.compose.BackHandler(enabled, onBack)
    }
}
