package com.nova.app

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry
import com.nova.ui.ChatController
import com.nova.ui.StatusScreen
import com.nova.ui.TinyVocaVoice
import com.nova.ui.VoiceResult
import com.nova.ui.llamaEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * The one place the app's state lives. The screen renders it and keeps no copy.
 * Every change writes exactly one diagnostic line, from the same object the screen draws.
 */
class AppState {
 var status: NovaStatus by mutableStateOf(NovaStatus.Starting)
 private set

 fun set(next: NovaStatus) {
 status = next
 Log.i("NOVA", Diagnostic.log(next))
 }
}

private const val BUNDLED_MIN_BYTES = 1_000_000L

class MainActivity : ComponentActivity() {

 private val appState = AppState()
 private val modelWorker = Executors.newSingleThreadExecutor()
 private lateinit var controller: ChatController
 private val modelDir: File by lazy { File(filesDir, "models") }
 private val bundledModel: File by lazy { File(modelDir, "nova-model.gguf") }

 override fun onCreate(savedInstanceState: Bundle?) {
 super.onCreate(savedInstanceState)

 val chatStore = AndroidChatStore(this)
 controller = ChatController(
 llamaEngine(),
 modelIo = { job -> modelWorker.execute(job) },
 dispatch = { job -> runOnUiThread(job) },
 store = chatStore,
 afterClose = { chatStore.close(); modelWorker.shutdown() }
 )
 modelDir.mkdirs()

 /* The voice list is data in the APK. A row that cannot be read is a line on the screen,
 never a picker that quietly comes up empty. */
 val voices: List = try {
 assets.open("voices.tsv").bufferedReader().use { VoiceCatalog.parse(it.readText()) }
 } catch (t: Throwable) {
 controller.voiceCatalogUnreadable("مش قادر أقرا ملف الأصوات جوّه التطبيق.")
 emptyList()
 }

 val phonemizer = ArzProcessPhonemizer(this)
 setContent {
 /* The picker is the only way a model gets in, and the choice is remembered so it is
 made once. The copy is done by the controller, which turns every failure into a
 line the screen shows. */
 val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
 if (uri != null) {
 val name = displayName(uri)
 controller.importModel(modelDir, name, open = { contentResolver.openInputStream(uri) }) { loaded ->
 getSharedPreferences("nova", MODE_PRIVATE).edit().putString("model", loaded).apply()
 }
 }
 }

 val prefs = remember { getSharedPreferences("nova", MODE_PRIVATE) }
 val voice = remember { mutableStateOf(voices.find { it.id == prefs.getString("voice", null) } ?: voices.firstOrNull()) }
 var voiceBusy by remember { mutableStateOf(false) }
 LaunchedEffect(controller.status) { appState.set(controller.status) }
 StatusScreen(
 status = controller.status,
 logo = painterResource(R.mipmap.ic_launcher),
 modelName = controller.modelName,
 messages = controller.messages,
 replyInProgress = controller.replyInProgress,
 modelReady = controller.modelReady,
 isLoading = controller.isLoading,
 onSend = controller::ask,
 onPickModel = { picker.launch(arrayOf("application/octet-stream", "*/*")) },
 voices = voices,
 onVoiceNotice = { showVoiceNotice() },
 selectedVoice = voice.value?.id,
 voiceBusy = voiceBusy,
 onPickVoice = { picked ->
 voice.value = picked
 prefs.edit().putString("voice", picked.id).apply()
 },
 onHear = play@{ text ->
 val picked = voice.value ?: return@play
 if (voiceBusy) return@play
 val speaker = when (picked.speaker) { "arzcs_male" -> 0; "arzcs_female" -> 1; else -> null }
 if (speaker == null) {
 controller.voiceFinished(picked, VoiceResult.Failed("voice_config", "الصوت المختار مش معروف للموديل."))
 return@play
 }
 val engine = TinyVocaVoice(assets, picked, phonemizer, speaker)
 voiceBusy = true
 controller.showWorking("بيشغّل الرد · ${picked.label}")
 engine.speak(text) { result ->
 engine.release()
 runOnUiThread {
 if (!isDestroyed) {
 voiceBusy = false
 controller.voiceFinished(picked, result)
 }
 }
 }
 }
 )
 LaunchedEffect(Unit) {
 /* The model ships inside the APK, so the first launch is a chat and not a setup screen.
 The copy happens off the main thread, and the controller only starts on a whole file. */
 val model = withContext(Dispatchers.IO) { chooseModel(prefs.getString("model", null)) }
 controller.start(modelDir, model)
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
 }.onFailure { Log.e("NOVA", "bundled_model_failed", it) }
 temp.delete()
 return if (target.isFile && target.length() > BUNDLED_MIN_BYTES) target.name else null
 }

 override fun onDestroy() {
 if (::controller.isInitialized) controller.close()
 super.onDestroy()
 }

 private fun showVoiceNotice() {
 val notice = runCatching {
 assets.open("licenses/VOICE-NOTICE.txt").bufferedReader().use { it.readText() }
 }.getOrElse { "ملف تراخيص الصوت مش مقروء." }
 AlertDialog.Builder(this).setTitle("تراخيص الصوت").setMessage(notice)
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

