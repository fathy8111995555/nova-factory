package com.nova.app

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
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
import com.nova.ui.ChatController
import com.nova.ui.access.AccessEvent
import com.nova.ui.access.AccessSnapshot
import com.nova.ui.access.next
import com.nova.ui.access.showsPermissions
import com.nova.ui.StatusScreen
import com.nova.ui.TinyVocaVoice
import com.nova.ui.VoiceInput
import com.nova.ui.VoiceResult
import com.nova.agent.asr.AsrFiles
import com.nova.ui.asr.MicLine
import com.nova.ui.asr.AsrInstall
import com.nova.ui.asr.AsrInstallPlan
import com.nova.ui.asr.NawahDownload
import com.nova.ui.asr.NawahDownloadScreen
import com.nova.ui.asr.SpokenLine
import com.nova.ui.asr.SpokenTurn
import com.nova.ui.books.CorpusStore
import com.nova.ui.llamaEngine
import com.nova.ui.model.ModelDownloader
import com.nova.ui.providers.GeminiEngine
import com.nova.ui.providers.OpenAiCompatibleEngine
import com.nova.ui.providers.Provider
import com.nova.ui.providers.ProviderMode
import com.nova.ui.providers.RouterEngine
import com.nova.ui.screens.AccessScreen
import com.nova.ui.screens.BooksScreen
import com.nova.ui.screens.DiagnosticsScreen
import com.nova.ui.screens.HomeScreen
import com.nova.ui.screens.ModelInstallScreen
import com.nova.ui.screens.NovaDestination
import com.nova.ui.screens.NovaShell
import com.nova.ui.screens.NovaTheme
import com.nova.ui.screens.SettingsScreen
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What the install screen draws while the model arrives. */
data class InstallState(
    val done: Long,
    val total: Long,
    val error: String?,
    val ask: Boolean = false,
    val canDownload: Boolean = false,
)

/** The one place the app's state lives. The screen renders it and keeps no copy. */
class AppState {
    var status: NovaStatus by mutableStateOf(NovaStatus.Starting)
        private set

    fun set(next: NovaStatus) {
        status = next
        Log.i("NOVA", Diagnostic.log(next))
    }
}

/**
 * The permissions page's state. Written from the UI thread, read by the same screen, and never
 * copied into a second place that could disagree with it.
 */
class AccessState {
    var snapshot: AccessSnapshot by mutableStateOf(AccessSnapshot())
        private set

    fun send(event: AccessEvent) {
        snapshot = snapshot.next(event)
    }
}

class MainActivity : ComponentActivity() {

    private val appState = AppState()
    private val accessState = AccessState()
    private lateinit var shizuku: ShizukuAccess
    private lateinit var micProbe: MicProbe
    private val modelWorker = Executors.newSingleThreadExecutor()
    private lateinit var controller: ChatController
    private lateinit var router: RouterEngine
    private lateinit var corpus: CorpusStore
    private lateinit var phonemizer: ArzProcessPhonemizer
    private val modelDir: File by lazy { File(filesDir, "models") }
    private val downloader by lazy { ModelDownloader(modelDir) }
    private val prefs by lazy { getSharedPreferences("nova", MODE_PRIVATE) }

    /* Keys are the one thing that must not sit in a plain file. Everything else stays in [prefs]. */
    private val secrets by lazy { Secrets.open(this, prefs) }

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

        /* Shizuku is asked, never assumed: the object reports only what the phone answers. */
        shizuku = ShizukuAccess(this) { event -> runOnUiThread { accessState.send(event) } }
        micProbe = MicProbe(this)
        shizuku.start()

        corpus = CorpusStore(this)
        phonemizer = ArzProcessPhonemizer(this)
        /* Every provider the settings list offers gets its own engine, and each reads its own key and
           model from the phone's storage at call time. Nothing here is baked into the build. */
        val engines = HashMap<Provider, com.nova.engine.InferenceEngine>()
        engines[Provider.GEMINI] = GeminiEngine(
            keyProvider = { secrets.getString("key_gemini", null) },
            modelProvider = { prefs.getString("model_gemini", prefs.getString("online_model", GeminiEngine.DEFAULT_MODEL)).orEmpty() },
        )
        Provider.online.filter { it != Provider.GEMINI }.forEach { entry ->
            engines[entry] = OpenAiCompatibleEngine(
                label = entry.id,
                baseUrl = {
                    val saved = prefs.getString("base_${entry.id}", "").orEmpty()
                    if (saved.isNotBlank()) saved else entry.baseUrl
                },
                keyProvider = { secrets.getString("key_${entry.id}", null) },
                modelProvider = {
                    val saved = prefs.getString("model_${entry.id}", "").orEmpty()
                    if (saved.isNotBlank()) saved else entry.defaultModel
                },
            )
        }
        router = RouterEngine(local = llamaEngine(), engines = engines)
        router.provider = Provider.byId(prefs.getString("provider", "local"))

        controller = ChatController(
            engine = router,
            modelIo = { job -> modelWorker.execute(job) },
            dispatch = { job -> runOnUiThread(job) },
            store = AndroidChatStore(this),
            afterClose = { modelWorker.shutdown() },
            /* The encrypted memory, through the port :ui knows: :ui may not see :memory. */
            memory = DeviceMemory(this),
            /* The memory block goes to the local model only; a cloud provider gets the conversation. */
            localOnly = { router.provider == Provider.LOCAL },
        )
        applyBooks(prefs.getBoolean("books", true))
        applyAgent(prefs.getBoolean("agent", false))

        setContent {
            NovaTheme {
                pendingApproval.value?.let { waiting -> ApprovalDialog(waiting, ::answerApproval) }
                /* Both permissions are asked for when they are used, never at first open. */
                /* Set when the microphone button is pressed without the permission: the grant is what
                   starts the turn, so the person does not have to press twice. */
                var micWanted by remember { mutableStateOf(false) }
                var micState by remember { mutableStateOf<VoiceInput.State>(VoiceInput.State.Idle) }
                val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    accessState.send(
                        AccessEvent.MicLanded(
                            granted = granted,
                            permanent = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO),
                        ),
                    )
                    if (granted && micWanted) {
                        micWanted = false
                        spokenLine.value = null
                        micTurn().start()
                        micState = micTurn().state
                    }
                }
                val noticePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                val askNotifications: () -> Unit = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        noticePermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                var accessDone by remember { mutableStateOf(prefs.getBoolean("access_done", false)) }
                var reopen by remember { mutableStateOf(false) }
                var install by remember { mutableStateOf<InstallState?>(null) }
                var downloadRequested by remember { mutableStateOf(false) }
                val access = accessState.snapshot

                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                    if (uri != null) {
                        val name = displayName(uri)
                        install = null
                        controller.importModel(modelDir, name, open = { contentResolver.openInputStream(uri) }) { loaded ->
                            prefs.edit().putString("model", loaded).apply()
                            DiagLog.add("model", "imported $loaded")
                        }
                    }
                }

                var destination by remember { mutableStateOf(NovaDestination.HOME) }
                var mode by remember { mutableStateOf(router.mode) }
                var picked by remember { mutableStateOf(Provider.byId(prefs.getString("provider", "local"))) }
                var apiKey by remember { mutableStateOf(secrets.getString("key_${picked.id}", "").orEmpty()) }
                var onlineModel by remember {
                    mutableStateOf(
                        prefs.getString("model_${picked.id}", picked.defaultModel).orEmpty(),
                    )
                }
                var baseUrl by remember { mutableStateOf(prefs.getString("base_${picked.id}", picked.baseUrl).orEmpty()) }
                var chosenModel by remember { mutableStateOf(prefs.getString("model", null)) }
                var voiceId by remember { mutableStateOf(prefs.getString("voice", null) ?: voices.firstOrNull()?.id) }
                var booksOn by remember { mutableStateOf(prefs.getBoolean("books", true)) }
                var agentOn by remember { mutableStateOf(prefs.getBoolean("agent", false)) }
                var facts by remember { mutableStateOf(CorpusFacts(0, 0)) }
                var titles by remember { mutableStateOf(listOf<String>()) }
                var ram by remember { mutableStateOf("—") }
                var voiceBusy by remember { mutableStateOf(false) }
                var tick by remember { mutableStateOf(0) }
                var localModels by remember { mutableStateOf(listOf<String>()) }
                var attempt by remember { mutableStateOf(0) }

                /* The speech model is 71.8 MB and is not in the APK either. The screen says the
                   size before a byte moves, and a metered network never starts it without a yes. */
                var asrDownload by remember {
                    mutableStateOf<NawahDownload>(
                        if (AsrOnDevice.missing(this@MainActivity).isEmpty()) NawahDownload.Done else NawahDownload.Idle,
                    )
                }
                var asrPlan by remember { mutableStateOf(AsrInstallPlan(AsrFiles.files)) }
                var asrMetered by remember { mutableStateOf(NawahDownloader.metered(this@MainActivity)) }
                var asrConsent by remember { mutableStateOf(false) }
                var asrCancel by remember { mutableStateOf<(() -> Unit)?>(null) }
                LaunchedEffect(Unit) {
                    if (asrDownload !is NawahDownload.Done) {
                        /* Hashing what is already on disk is disk work, so it does not happen on
                           the thread that draws the screen. */
                        asrPlan = withContext(Dispatchers.IO) { AsrInstall.plan(AsrOnDevice.dir(this@MainActivity)) }
                        asrMetered = NawahDownloader.metered(this@MainActivity)
                    }
                }

                LaunchedEffect(attempt) {
                    val ready = withContext(Dispatchers.IO) { chooseModel(prefs.getString("model", null)) }
                    if (ready != null) {
                        prefs.edit().putString("model", ready).apply()
                        chosenModel = ready
                        install = null
                        controller.start(modelDir, ready)
                    } else {
                        /* First run: the APK carries no model. It is downloaded once, and the screen
                           says how big it is before a single byte moves. */
                        install = InstallState(
                            0, ModelDownloader.BYTES, null,
                            ask = true, canDownload = true,
                        )
                    }
                }

                /* The yes from the screen above. Nothing moves until it is given. */
                LaunchedEffect(downloadRequested) {
                    if (!downloadRequested) return@LaunchedEffect
                    install = InstallState(0, ModelDownloader.BYTES, null)
                    val failure = withContext(Dispatchers.IO) {
                        downloader.download { done, total ->
                            runOnUiThread { install = InstallState(done, total, null) }
                        }
                    }
                    if (failure == null) {
                        install = null
                        prefs.edit().putString("model", ModelDownloader.NAME).apply()
                        chosenModel = ModelDownloader.NAME
                        controller.start(modelDir, ModelDownloader.NAME)
                    } else {
                        install = InstallState(
                            0, ModelDownloader.BYTES, failure,
                            canDownload = true,
                        )
                        DiagLog.error("model", "download failed: $failure")
                    }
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
                /* The turn ends on the microphone's own thread, so the screen reads the session until
                   it says the turn is over. Nothing here decides the end; the rule in :agent does. */
                LaunchedEffect(micState is VoiceInput.State.Listening) {
                    while (micState is VoiceInput.State.Listening) {
                        delay(120)
                        micState = micTurn().sync()
                    }
                }

                val waiting = install
                val onPage = reopen || access.showsPermissions(accessDone)
                /* Opening the page reads the microphone from the phone itself. Without this the card
                   said «لسه ما اتطلبش» while Android had already granted it, because the only thing
                   that ever set the state was this app's own request. */
                LaunchedEffect(onPage) {
                    if (onPage) {
                        micObserved()
                        askNotifications()
                    }
                }
                if (onPage) {
                    AccessScreen(
                        snapshot = access,
                        firstRun = !prefs.getBoolean("access_done", false) && !reopen,
                        onPair = { shizuku.openManager() },
                        onAsk = {
                            askNotifications()
                            shizuku.askGrant()
                        },
                        onCancel = { shizuku.cancel() },
                        onReset = { shizuku.reset() },
                        onReconnect = { shizuku.probe() },
                        onSkip = {
                            /* Fa's line: no Shizuku and no microphone still opens the app. */
                            accessState.send(AccessEvent.Skip)
                            prefs.edit().putBoolean("access_done", true).apply()
                            accessDone = true
                            reopen = false
                        },
                        onMicAsk = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
                        onMicTest = {
                            micProbe.record(
                                2,
                                { seconds -> runOnUiThread { accessState.send(AccessEvent.MicRecorded(seconds)) } },
                                { reason -> runOnUiThread { accessState.send(AccessEvent.MicStopped(reason)) } },
                            )
                        },
                        onAppSettings = {
                            startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null),
                                ),
                            )
                        },
                        /* «رجوع»: the decision already stands, so this closes the page and does not
                           write it again. «مش عايز» is the decision, and it is the only one. */
                        onDone = { reopen = false },
                    )
                } else if (waiting != null) {
                    ModelInstallScreen(
                        done = waiting.done,
                        total = waiting.total,
                        error = waiting.error,
                        ask = waiting.ask,
                        canDownload = waiting.canDownload,
                        onRetry = { downloadRequested = true },
                        onPickFile = { picker.launch(arrayOf("application/octet-stream", "*/*")) },
                        onOpenSettings = { openAppSettings() },
                    )
                } else if (asrDownload !is NawahDownload.Done) {
                    NawahDownloadScreen(
                        state = asrDownload,
                        plan = asrPlan,
                        metered = asrMetered,
                        consent = asrConsent,
                        onConsent = { asrConsent = it },
                        onStart = {
                            asrCancel = NawahDownloader.start(
                                context = this@MainActivity,
                                post = { state -> asrDownload = state },
                                onUi = { job -> runOnUiThread(job) },
                            )
                        },
                        onCancel = {
                            asrCancel?.invoke()
                            asrCancel = null
                        },
                    )
                } else {
                NovaShell(current = destination, onPick = { destination = it }) { screen ->
                    when (screen) {
                        NovaDestination.HOME -> HomeScreen(
                            headline = statusLine(controller.status),
                            modelLine = controller.modelName ?: "بيتحمّل",
                            providerLine = if (picked == Provider.LOCAL) "الموديل المحلي · llama.cpp" else "${picked.label} · $onlineModel",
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
                            /* The wording lives in MicLine, so the screen holds no copy of it and
                               the cases are tested on the JVM. The words arrive on the decode
                               thread, which is why the line is Compose state. */
                            micLine = MicLine.of(micState, spokenLine.value),
                            micListening = micState is VoiceInput.State.Listening,
                            onMic = mic@{
                                if (micState is VoiceInput.State.Listening) {
                                    micState = micTurn().stop()
                                    return@mic
                                }
                                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                    micWanted = true
                                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                                    return@mic
                                }
                                spokenLine.value = null
                                micTurn().start()
                                micState = micTurn().state
                            },
                            logo = painterResource(R.mipmap.ic_launcher),
                            modelName = controller.modelName,
                            onOpenSettings = { destination = NovaDestination.SETTINGS },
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
                            provider = picked,
                            onProvider = { entry ->
                                picked = entry
                                mode = if (entry == Provider.LOCAL) ProviderMode.LOCAL else ProviderMode.ONLINE
                                prefs.edit().putString("provider", entry.id).apply()
                                router.provider = entry
                                apiKey = secrets.getString("key_${entry.id}", "").orEmpty()
                                onlineModel = prefs.getString("model_${entry.id}", entry.defaultModel).orEmpty()
                                baseUrl = prefs.getString("base_${entry.id}", entry.baseUrl).orEmpty()
                                DiagLog.add("settings", "provider=${entry.id}")
                                controller.start(modelDir, chosenModel)
                            },
                            hasKey = { entry ->
                                entry == Provider.LOCAL || !secrets.getString("key_${entry.id}", "").orEmpty().isBlank()
                            },
                            apiKey = apiKey,
                            onApiKey = { apiKey = it },
                            onSaveKey = {
                                secrets.edit().putString("key_${picked.id}", apiKey.trim()).apply()
                                prefs.edit()
                                    .putString("model_${picked.id}", onlineModel.trim())
                                    .putString("base_${picked.id}", baseUrl.trim())
                                    .putString("provider", picked.id)
                                    .apply()
                                mode = ProviderMode.ONLINE
                                router.provider = picked
                                DiagLog.add("settings", "saved ${picked.id}, model ${onlineModel.trim()}")
                                controller.start(modelDir, chosenModel)
                            },
                            onlineModel = onlineModel,
                            onOnlineModel = { onlineModel = it },
                            baseUrl = baseUrl,
                            onBaseUrl = { baseUrl = it },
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
                            agentOn = agentOn,
                            onAgentOn = { on ->
                                agentOn = on
                                prefs.edit().putBoolean("agent", on).apply()
                                applyAgent(on)
                                DiagLog.add("settings", "agent loop=$on")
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
                            onAccess = { reopen = true },
                        )

                        NovaDestination.DIAG -> DiagnosticsScreen(
                            model = controller.modelName ?: "مفيش موديل محمّل",
                            engine = if (picked == Provider.LOCAL) "llama.cpp (على الجهاز)" else picked.id,
                            provider = if (picked == Provider.LOCAL) "محلي" else picked.label,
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
    }

    override fun onResume() {
        super.onResume()
        /* Coming back from Shizuku's own app or from the system settings: read the phone again,
           both permissions, and do not guess either of them. */
        if (::shizuku.isInitialized) shizuku.probe()
        micObserved()
    }

    /** The microphone's real answer, taken from the permission itself. */
    private fun micObserved() {
        val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val permanent = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        accessState.send(AccessEvent.MicObserved(granted, permanent))
    }

    /* One spoken turn, the same object the unit tests drive. Built on first use, so a phone that
       never speaks never opens a microphone. */
    private var spokenTurn: VoiceInput? = null

    private fun micTurn(): VoiceInput = spokenTurn ?: VoiceInput(
        source = com.nova.app.mic.MicSource(this),
        /* The audio of a finished turn goes to the recogniser. It is handed on once, on the
           microphone's thread, so the decode is moved to its own worker and the screen reads the
           result back as state. */
        onAudio = { samples ->
            DiagLog.add("mic", "a turn ended with ${samples.size} samples")
            speechTurn().heard(samples)
        },
    ).also { spokenTurn = it }

    /* One decode at a time, and the answer is Compose state so the Arabic line redraws when the
       words arrive. The recogniser is built on first use: a phone that never speaks never opens
       the 72 MB of model. */
    private val asrWorker = Executors.newSingleThreadExecutor()
    private val spokenLine = mutableStateOf<SpokenLine?>(null)
    private var speech: SpokenTurn? = null

    private fun speechTurn(): SpokenTurn = speech ?: SpokenTurn(
        recognizer = AsrOnDevice.recognizer(this),
        work = { job -> asrWorker.execute(job) },
        done = { line ->
            runOnUiThread {
                spokenLine.value = line
                DiagLog.add("asr", SpokenTurn.describe(line))
            }
        },
        log = { text -> DiagLog.add("asr", text) },
    ).also { speech = it }

    override fun onDestroy() {
        spokenTurn?.stop()
        asrWorker.shutdown()
        if (::controller.isInitialized) controller.close()
        if (::shizuku.isInitialized) shizuku.close()
        if (::micProbe.isInitialized) micProbe.close()
        super.onDestroy()
    }

    /** Grounding: the corpus answers first, the model writes the answer. */
    /**
     * Turns the tool loop on or off.
     *
     * Off is the plain chat path, untouched. On, a question is asked, one tool runs, the result goes
     * back to the model and the round repeats until the model writes its completion block or the loop
     * stops for a reason it can say in Arabic. Writes stay off until there is a permission gate in
     * front of them, so the loop can read the workspace but cannot change it yet.
     */
    private fun applyAgent(on: Boolean) {
        if (!on) {
            controller.toolLoop = null
            return
        }
        val workspace = com.nova.agent.Workspace(java.io.File(filesDir, "workspace").apply { mkdirs() })
        controller.toolLoop = com.nova.agent.ToolLoop(
            tools = workspace.tools,
            /* The gate digests the files an action names, so it has to be told where they live; the
               same root the tools already write through, not a second one. */
            workspace = workspace.root,
            budget = com.nova.agent.ContextBudget(
                countTokens = { text -> router.countTokens(text) ?: com.nova.engine.PromptBudget.ceiling(text) },
                /* The whole window, less the reply's room, less what the loop's own turn costs, less
                   the template wrapper it is sent inside: the budget measures the body, and the rest
                   is already spent before the body starts. */
                room = (com.nova.engine.PromptBudget.room(router.contextSize()) - controller.turnOverheadTokens())
                    .coerceAtLeast(512),
            ),
            ask = { prompt ->
                controller.askOnce(prompt) { parsed, ms ->
                    /* The block is readable this early: the number goes in the log so the claim can
                       be checked instead of believed. */
                    DiagLog.add("agent", "first block ${parsed::class.simpleName} after ${ms}ms")
                }
            },
            /* Nothing that changes the phone runs without this answer. The gate asks here, the
               screen shows the line, and a person taps yes; no answer in two minutes is a no. */
            gate = com.nova.agent.Gate({ approval -> askApproval(approval) }),
        )
        DiagLog.add("agent", "loop on, tools=${workspace.tools.size}")
    }

    /** The action waiting for an answer, drawn over the chat while it waits. */
    private val pendingApproval = mutableStateOf<com.nova.agent.Approval?>(null)
    private val approvalAnswer = java.util.concurrent.ArrayBlockingQueue<com.nova.agent.Answer>(1)

    private fun askApproval(approval: com.nova.agent.Approval): com.nova.agent.Answer {
        approvalAnswer.clear()
        /* Shown, then decided, then gone - each step waited on before the next. A dialog left on
           screen after the decision is a tap that cannot count, which reads as a lost approval. */
        val shown = java.util.concurrent.CountDownLatch(1)
        runOnUiThread {
            pendingApproval.value = approval
            shown.countDown()
        }
        shown.await(2, java.util.concurrent.TimeUnit.SECONDS)
        DiagLog.add("agent", "approval asked: ${approval.tool}")
        val answer = approvalAnswer.poll(120, java.util.concurrent.TimeUnit.SECONDS)
            ?: approvalAnswer.poll()
            ?: com.nova.agent.Answer.NO
        val gone = java.util.concurrent.CountDownLatch(1)
        runOnUiThread {
            if (pendingApproval.value === approval) pendingApproval.value = null
            gone.countDown()
        }
        gone.await(2, java.util.concurrent.TimeUnit.SECONDS)
        DiagLog.add("agent", "approval ${approval.tool}: $answer")
        return answer
    }

    /**
     * One tap, and the question closes in the same frame.
     *
     * A tap that arrives when nothing is on screen is not an answer to anything, so it is logged and
     * dropped: a press that lands after the window closed can never look like a yes.
     */
    private fun answerApproval(answer: com.nova.agent.Answer) {
        if (pendingApproval.value == null) {
            DiagLog.add("agent", "a tap came after the question closed, ignored")
            return
        }
        pendingApproval.value = null
        approvalAnswer.offer(answer)
    }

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
    /** The way out of a failed install: the phone's own settings for this app. */
    private fun openAppSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
        }
    }

    private fun chooseModel(saved: String?): String? {
        val files = modelDir.listFiles()?.filter { it.isFile && it.name.endsWith(".gguf", true) }.orEmpty()
        files.find { it.name == saved }?.let { return it.name }
        return files.maxByOrNull { it.length() }?.name
    }

    private fun ramLine(): String {
        val info = ActivityManager.MemoryInfo()
        (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        val used = (info.totalMem - info.availMem) / (1024L * 1024L)
        val total = info.totalMem / (1024L * 1024L)
        return "$used / $total ميجا"
    }

    private fun statusLine(status: NovaStatus): String = Diagnostic.line(status).text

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
