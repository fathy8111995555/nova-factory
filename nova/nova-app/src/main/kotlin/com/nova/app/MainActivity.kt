package com.nova.app

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import com.nova.core.CorpusFacts
import com.nova.core.DiagLog
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry
import com.nova.ui.ArzProcessPhonemizer
import com.nova.ui.ChatController
import com.nova.ui.StatusScreen
import com.nova.ui.TinyVocaVoice
import com.nova.ui.VoiceResult
import com.nova.ui.books.CorpusStore
import com.nova.ui.llamaEngine
import com.nova.ui.providers.GeminiEngine
import com.nova.ui.providers.ProviderMode
import com.nova.ui.providers.RouterEngine
import com.nova.ui.screens.BooksScreen
import com.nova.ui.screens.DiagnosticsScreen
import com.nova.ui.screens.HomeScreen
import com.nova.ui.screens.NovaDestination
import com.nova.ui.screens.NovaShell
import com.nova.ui.screens.NovaTheme
import com.nova.ui.screens.SettingsScreen
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val BUNDLED_MIN_BYTES = 1_000_000L

/** The one place the app's state lives. The screen renders it and keeps no copy. */
class AppState {
    var status: NovaStatus by mutableStateOf(NovaStatus.Starting)
        private set

    fun set(next: NovaStatus) {
        status = next
        Log.i("NOVA", Diagnostic.log(next))
    }
}

class MainActivity : ComponentActivity() {

    private val appState = AppState()
    private val modelWorker = Executors.newSingleThreadExecutor()
    private lateinit var controller: ChatController
    private lateinit var router: RouterEngine
    private lateinit var corpus: CorpusStore
    private lateinit var phonemizer: ArzProcessPhonemizer
    private val modelDir: File by lazy { File(filesDir, "models") }
    private val bundledModel: File by lazy { File(modelDir, "nova-model.gguf") }
    private val prefs by lazy { getSharedPreferences("nova", MODE_PRIVATE) }

    private val voices: List<VoiceEntry> by lazy {
        try {
            assets.open("voices.tsv").bufferedReader().use { VoiceCatalog.parse(it.readText()) }
        } catch (t: Throwable) {
            DiagLog.error("voice", "voices.tsv: $t")
            emptyList()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        modelDir.mkdirs()

        corpus = CorpusStore(this)
        phonemizer = ArzProcessPhonemizer(this)
        router = RouterEngine(
            local = llamaEngine(),
            online = GeminiEngine(
                keyProvider = { prefs.getString("api_key", null) },
                modelProvider = { prefs.getString("online_model", GeminiEngine.DEFAULT_MODEL).orEmpty() },
            ),
        )
        router.mode = if (prefs.getString("provider", "local") == "online") ProviderMode.ONLINE else ProviderMode.LOCAL

        controller = ChatController(
            engine = router,
            modelIo = { job -> modelWorker.execute(job) },
            dispatch = { job -> runOnUiThread(job) },
            store = AndroidChatStore(this),
            afterClose = { modelWorker.shutdown() },
        )
        applyBooks(prefs.getBoolean("books", true))

        setContent {
            NovaTheme {
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                    if (uri != null) {
                        val name = displayName(uri)
                        controller.importModel(modelDir, name, open = { contentResolver.openInputStream(uri) }) { loaded ->
                            prefs.edit().putString("model", loaded).apply()
                            DiagLog.add("model", "imported $loaded")
                        }
                    }
                }

                var destination by remember { mutableStateOf(NovaDestination.HOME) }
                var mode by remember { mutableStateOf(router.mode) }
                var apiKey by remember { mutableStateOf(prefs.getString("api_key", "").orEmpty()) }
                var onlineModel by remember { mutableStateOf(prefs.getString("online_model", GeminiEngine.DEFAULT_MODEL).orEmpty()) }
                var chosenModel by remember { mutableStateOf(prefs.getString("model", null)) }
                var voiceId by remember { mutableStateOf(prefs.getString("voice", null)) }
                var booksOn by remember { mutableStateOf(prefs.getBoolean("books", true)) }
                var facts by remember { mutableStateOf(CorpusFacts(0, 0)) }
                var titles by remember { mutableStateOf(listOf<String>()) }
                var ram by remember { mutableStateOf("—") }
                var voiceBusy by remember { mutableStateOf(false) }
                var tick by remember { mutableStateOf(0) }
                var localModels by remember { mutableStateOf(listOf<String>()) }

                LaunchedEffect(Unit) {
                    val model = withContext(Dispatchers.IO) { chooseModel(prefs.getString("model", null)) }
                    if (model != null) prefs.edit().putString("model", model).apply()
                    controller.start(modelDir, model)
                }
                LaunchedEffect(Unit) {
                    withContext(Dispatchers.IO) { corpus.installIfNeeded() }
                    facts = withContext(Dispatchers.IO) { corpus.facts() }
                    titles = withContext(Dispatchers.IO) { corpus.titles() }
                    DiagLog.add("corpus", "books=${facts.books} passages=${facts.passages}")
                }
                LaunchedEffect(Unit) {
                    while (true) {
                        ram = ramLine()
                        localModels = modelDir.listFiles()
                            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
                            ?.map { it.name }
                            ?.sorted()
                            .orEmpty()
                        tick++
                        delay(2000)
                    }
                }
                LaunchedEffect(controller.status) { appState.set(controller.status) }

                NovaShell(current = destination, onPick = { destination = it }) { screen ->
                    when (screen) {
                        NovaDestination.HOME -> HomeScreen(
                            headline = statusLine(controller.status),
                            modelLine = controller.modelName ?: "بيتحمّل",
                            providerLine = if (mode == ProviderMode.LOCAL) "الموديل المحلي · llama.cpp" else "Gemini · $onlineModel",
                            facts = facts,
                            onChat = { destination = NovaDestination.CHAT },
                            onBooks = { destination = NovaDestination.BOOKS },
                            onSettings = { destination = NovaDestination.SETTINGS },
                        )

                        NovaDestination.CHAT -> StatusScreen(
                            status = controller.status,
                            messages = controller.messages,
                            replyInProgress = controller.replyInProgress,
                            modelReady = controller.modelReady,
                            isLoading = controller.isLoading,
                            onSend = controller::ask,
                            onPickModel = { picker.launch(arrayOf("application/octet-stream", "*/*")) },
                            voices = voices,
                            selectedVoice = voiceId,
                            onPickVoice = { picked ->
                                voiceId = picked.id
                                prefs.edit().putString("voice", picked.id).apply()
                            },
                            onHear = play@{ text ->
                                val picked = voices.find { it.id == voiceId } ?: return@play
                                if (voiceBusy) return@play
                                val speaker = when (picked.speaker) {
                                    "arzcs_male" -> 0
                                    "arzcs_female" -> 1
                                    else -> null
                                }
                                if (speaker == null) {
                                    controller.voiceFinished(picked, VoiceResult.Failed("voice_config", "الصوت المختار مش معروف للموديل."))
                                    return@play
                                }
                                val voice = TinyVocaVoice(assets, picked, phonemizer, speaker)
                                voiceBusy = true
                                controller.showWorking("بيشغّل الرد · ${picked.label}")
                                voice.speak(text) { result ->
                                    voice.release()
                                    runOnUiThread {
                                        if (!isDestroyed) {
                                            voiceBusy = false
                                            controller.voiceFinished(picked, result)
                                        }
                                    }
                                }
                            },
                            voiceBusy = voiceBusy,
                            onVoiceNotice = { showVoiceNotice() },
                            logo = painterResource(R.mipmap.ic_launcher),
                            modelName = controller.modelName,
                        )

                        NovaDestination.BOOKS -> BooksScreen(
                            facts = facts,
                            titles = titles,
                            onSearch = { query ->
                                val found = corpus.search(query, 6)
                                DiagLog.add("books", "search \"${query.take(40)}\" -> ${found.size}")
                                found
                            },
                            onAsk = { passage ->
                                controller.ask("اشرح المقطع ده من كتاب ${passage.bookTitle}:\n${passage.text.take(600)}")
                                destination = NovaDestination.CHAT
                            },
                        )

                        NovaDestination.SETTINGS -> SettingsScreen(
                            mode = mode,
                            onMode = { picked ->
                                mode = picked
                                prefs.edit().putString("provider", if (picked == ProviderMode.ONLINE) "online" else "local").apply()
                                router.mode = picked
                                DiagLog.add("settings", "provider=${picked.name}")
                                controller.start(modelDir, chosenModel)
                            },
                            apiKey = apiKey,
                            onApiKey = { apiKey = it },
                            onSaveKey = {
                                prefs.edit().putString("api_key", apiKey.trim()).putString("online_model", onlineModel.trim()).apply()
                                mode = ProviderMode.ONLINE
                                router.mode = ProviderMode.ONLINE
                                DiagLog.add("settings", "online key saved, ${onlineModel.trim()}")
                                controller.start(modelDir, chosenModel)
                            },
                            onlineModel = onlineModel,
                            onOnlineModel = { onlineModel = it },
                            localModels = localModels,
                            chosenModel = chosenModel,
                            onChooseModel = { name ->
                                chosenModel = name
                                prefs.edit().putString("model", name).apply()
                                if (mode == ProviderMode.LOCAL) controller.start(modelDir, name)
                                DiagLog.add("settings", "local model=$name")
                            },
                            voices = voices,
                            selectedVoice = voiceId,
                            onChooseVoice = { id ->
                                voiceId = id
                                prefs.edit().putString("voice", id).apply()
                            },
                            booksOn = booksOn,
                            onBooksOn = { on ->
                                booksOn = on
                                prefs.edit().putBoolean("books", on).apply()
                                applyBooks(on)
                                DiagLog.add("settings", "books grounding=$on")
                            },
                            facts = facts,
                            onDiagnostics = { destination = NovaDestination.DIAG },
                            onLicenses = { showVoiceNotice() },
                        )

                        NovaDestination.DIAG -> DiagnosticsScreen(
                            model = controller.modelName ?: "مفيش موديل محمّل",
                            engine = if (mode == ProviderMode.LOCAL) "llama.cpp (على الجهاز)" else "gemini (أونلاين)",
                            provider = if (mode == ProviderMode.LOCAL) "محلي" else "أونلاين",
                            ram = ram,
                            facts = facts,
                            lastError = DiagLog.lastError(),
                            log = remember(tick) { DiagLog.snapshot().reversed() },
                            onClear = {
                                DiagLog.clear()
                                tick++
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (::controller.isInitialized) controller.close()
        super.onDestroy()
    }

    /** Grounding: the corpus answers first, the model writes the answer. */
    private fun applyBooks(on: Boolean) {
        if (!on) {
            controller.useBooks(null)
            return
        }
        controller.useBooks { question ->
            corpus.search(question, 4).map { passage ->
                val heading = passage.heading?.let { " · $it" }.orEmpty()
                "${passage.bookTitle}$heading\n${passage.text.take(900)}"
            }
        }
    }

    /**
     * Which model to load. The one that ships in the APK is a floor, not a ceiling: a model dropped
     * into the app's own storage is picked instead, largest first, so swapping in a bigger model needs
     * no rebuild and no screen. A remembered choice wins over both.
     */
    private fun chooseModel(saved: String?): String? {
        val files = modelDir.listFiles()?.filter { it.isFile && it.name.endsWith(".gguf", true) }.orEmpty()
        files.find { it.name == saved }?.let { return it.name }
        files.maxByOrNull { it.length() }?.let { return it.name }
        return installBundledModel()
    }

    /**
     * Puts the model that ships in the APK into the app's own storage, once.
     *
     * The name is fixed, so a second launch finds it and skips the copy. A half-written file
     * never becomes the target: it lands as .part and is renamed only after its size checks out.
     */
    private fun installBundledModel(): String? {
        val target = bundledModel
        if (target.isFile && target.length() > BUNDLED_MIN_BYTES) return target.name
        val temp = File(modelDir, "nova-model.part")
        runCatching {
            modelDir.mkdirs()
            assets.open("model.gguf").use { input -> temp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            check(temp.length() > BUNDLED_MIN_BYTES) { "the bundled model is missing or truncated" }
            if (target.exists() && !target.delete()) error("cannot replace the old model")
            check(temp.renameTo(target)) { "cannot move the model into place" }
            DiagLog.add("model", "installed bundled model ${target.length()} bytes")
        }.onFailure {
            Log.e("NOVA", "bundled_model_failed", it)
            DiagLog.error("model", "bundled install failed: $it")
        }
        temp.delete()
        return if (target.isFile && target.length() > BUNDLED_MIN_BYTES) target.name else null
    }

    private fun ramLine(): String {
        val info = ActivityManager.MemoryInfo()
        (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        val used = (info.totalMem - info.availMem) / (1024L * 1024L)
        val total = info.totalMem / (1024L * 1024L)
        return "$used / $total ميجا"
    }

    private fun statusLine(status: NovaStatus): String = when (status) {
        is NovaStatus.Ready -> "جاهز · ${status.model}"
        is NovaStatus.Working -> status.step
        is NovaStatus.Standby -> status.hint
        is NovaStatus.Failed -> "فيه خطأ: ${status.cause}"
        NovaStatus.Starting -> "بيبدأ"
    }

    private fun showVoiceNotice() {
        val notice = runCatching {
            assets.open("licenses/VOICE-NOTICE.txt").bufferedReader().use { it.readText() }
        }.getOrElse { "ملف تراخيص الصوت مش مقروء." }
        android.app.AlertDialog.Builder(this).setTitle("تراخيص الصوت").setMessage(notice)
            .setPositiveButton("قفل", null).show()
    }

    /** The name the picker reports, which is what the file is called in Downloads. */
    private fun displayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment
    }
}
