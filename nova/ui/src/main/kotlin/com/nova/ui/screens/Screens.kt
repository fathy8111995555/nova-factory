package com.nova.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.core.CorpusFacts
import com.nova.core.DiagEvent
import com.nova.core.Passage
import com.nova.core.VoiceEntry
import com.nova.ui.providers.Provider
import com.nova.ui.model.ModelDownloader

private val cardShape = RoundedCornerShape(21.dp)
private val optionShape = RoundedCornerShape(13.dp)

@Composable
internal fun NovaHeader(kicker: String, title: String, hint: String, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(kicker, color = NovaPalette.gold, style = NovaType.overline)
            Text(title, color = NovaPalette.text, style = NovaType.heading)
            Text(hint, color = NovaPalette.dim, style = NovaType.body)
        }
        if (trailing == null) NovaMark(Modifier.size(41.dp)) else trailing()
    }
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().shadow(5.dp, cardShape, ambientColor = NovaPalette.shade, spotColor = NovaPalette.shade)
        .clip(cardShape).background(Brush.verticalGradient(listOf(NovaPalette.surfaceHi, NovaPalette.surface)))
        .border(1.dp, Brush.verticalGradient(listOf(NovaPalette.edge, NovaPalette.line)), cardShape)
        .padding(14.dp), content = content)
}

@Composable
internal fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(NovaPalette.line))
}

@Composable
internal fun Section(number: String, title: String, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(number, color = NovaPalette.gold, fontSize = 11.sp,
                modifier = Modifier.clip(optionShape).background(NovaPalette.goldWash).padding(horizontal = 8.dp, vertical = 4.dp))
            Text(title, color = NovaPalette.text, style = NovaType.section)
        }
        if (detail != null) Text(detail, color = NovaPalette.dim, fontSize = 12.sp, lineHeight = 18.sp)
        Panel(content = content)
    }
}

@Composable
fun HomeScreen(headline: String, modelLine: String, providerLine: String, facts: CorpusFacts,
               onChat: () -> Unit, onBooks: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(2.dp))
        Column(Modifier.fillMaxWidth().shadow(12.dp, cardShape, ambientColor = NovaPalette.shade, spotColor = NovaPalette.shade)
            .clip(cardShape).background(Brush.radialGradient(listOf(NovaPalette.goldWash, NovaPalette.surface, NovaPalette.ink)))
            .border(1.dp, Brush.verticalGradient(listOf(NovaPalette.goldDim, NovaPalette.line)), cardShape).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            NovaOrbit(Modifier.size(118.dp))
            Text("نوفا", color = NovaPalette.text, style = NovaType.display)
            Text("مساعدك للسؤال والمعرفة", color = NovaPalette.gold, fontSize = 14.sp)
            Text(headline, color = NovaPalette.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
            Button(onClick = onChat, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("ابدأ الشات", fontWeight = FontWeight.Bold) }
        }
        ActionTile("الكتب", if (facts.books > 0) corpusLine(facts) else "البحث في الكتب", onBooks)
        ActionTile("الإعدادات", "المزوّد والصوت والموديلات", onSettings)
        Panel {
            FactRow("المزوّد", providerLine)
            Hairline()
            FactRow("الموديل", modelLine)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun ActionTile(title: String, hint: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().shadow(3.dp, optionShape).clip(optionShape)
        .background(Brush.horizontalGradient(listOf(NovaPalette.surface, NovaPalette.surfaceHi)))
        .border(1.dp, NovaPalette.line, optionShape).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 60.dp).padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = NovaPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (hint.isNotBlank()) Text(hint, color = NovaPalette.dim, fontSize = 12.sp, lineHeight = 18.sp)
        }
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Canvas(Modifier.size(13.dp)) {
            val tip = size.width * (if (rtl) .27f else .73f)
            val tail = size.width * (if (rtl) .73f else .27f)
            val mid = Offset(tip, size.height * .5f)
            drawLine(NovaPalette.gold, Offset(tail, size.height * .16f), mid, 1.5.dp.toPx(), StrokeCap.Round)
            drawLine(NovaPalette.gold, mid, Offset(tail, size.height * .84f), 1.5.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
fun BooksScreen(facts: CorpusFacts, titles: List<String>, onSearch: (String) -> List<Passage>, onAsk: (Passage) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Passage>()) }
    var searched by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun search() {
        if (query.isBlank()) return
        results = onSearch(query.trim())
        searched = true
        focus.clearFocus()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item {
            NovaHeader("مكتبة نوفا", "الكتب", if (facts.books > 0) corpusLine(facts) else "المكتبة بتتجهّز")
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f), singleLine = true,
                    shape = optionShape, label = { Text("ابحث في الكتب") })
                Button(onClick = { search() }, enabled = query.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) { Text("ابحث") }
            }
        }
        if (searched) {
            if (results.isEmpty()) {
                item {
                    NovaStateCard("البحث في المكتبة", "مفيش نتائج", "جرّب كلمة أقصر أو اسم كتاب.",
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
            } else item {
                Text("نتائج البحث · ${results.size}", color = NovaPalette.gold, style = NovaType.overline,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp))
            }
            items(results) { p ->
                Panel(Modifier.padding(horizontal = 16.dp)) {
                    Text(p.bookTitle, color = NovaPalette.gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    p.heading?.let { Text(it, color = NovaPalette.dim, fontSize = 12.sp) }
                    Spacer(Modifier.height(7.dp))
                    Text(p.text.take(320), color = NovaPalette.text, fontSize = 14.sp, lineHeight = 23.sp)
                    TextButton(onClick = { onAsk(p) }) { Text("اسأل نوفا عن المقطع") }
                }
            }
        } else if (titles.isEmpty()) {
            item {
                NovaStateCard("مكتبة نوفا", "المكتبة بتتجهّز", "العناوين هتظهر هنا لما الكتب تبقى جاهزة.",
                    modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else {
            item {
                Text("رف الكتب", color = NovaPalette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp))
            }
            items(titles) { title ->
                Panel(Modifier.padding(horizontal = 16.dp)) { Text(title, color = NovaPalette.text, fontSize = 14.sp) }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    provider: Provider, onProvider: (Provider) -> Unit, hasKey: (Provider) -> Boolean,
    apiKey: String, onApiKey: (String) -> Unit, onSaveKey: () -> Unit,
    onlineModel: String, onOnlineModel: (String) -> Unit,
    baseUrl: String, onBaseUrl: (String) -> Unit,
    localModels: List<String>, chosenModel: String?, onChooseModel: (String) -> Unit,
    voices: List<VoiceEntry>, selectedVoice: String?, onChooseVoice: (String) -> Unit,
    booksOn: Boolean, onBooksOn: (Boolean) -> Unit, facts: CorpusFacts,
    onDiagnostics: () -> Unit, onLicenses: () -> Unit,
    onAccess: () -> Unit = {},
    /* Last, and defaulted: a caller written before the agent switch existed keeps compiling, and
       the device test that calls this positionally did not have to change. */
    agentOn: Boolean = false, onAgentOn: (Boolean) -> Unit = {},
) {
    val online = provider != Provider.LOCAL
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("nova_settings_scroll")) {
        NovaHeader("تخصيص نوفا", "الإعدادات", "اختار نوفا بترد إزاي، وبأي صوت.") { NovaOrbit(Modifier.size(72.dp)) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
            Section("٠١", "المزوّد", "كل المزوّدين هنا. اللي من غير مفتاح بيبان معطّل ومكتوب جنبه «محتاج مفتاح».") {
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Option(
                        Provider.LOCAL.label, Provider.LOCAL.note,
                        selected = provider == Provider.LOCAL,
                    ) { onProvider(Provider.LOCAL) }
                    Provider.online.forEach { entry ->
                        /* A provider without a key stays tappable: tapping it is how the key field
                           appears, so dimming it into a dead row would make the first key
                           impossible to enter. It says «محتاج مفتاح» and the chat refuses with the
                           same sentence until the key is saved. */
                        val ready = hasKey(entry)
                        Option(
                            entry.label,
                            if (ready) entry.note else "محتاج مفتاح",
                            selected = provider == entry,
                        ) { onProvider(entry) }
                    }
                }
                if (online) {
                    Spacer(Modifier.height(10.dp))
                    Hairline()
                    Spacer(Modifier.height(8.dp))
                    Text(provider.note, color = NovaPalette.dim, fontSize = 12.sp)
                    Spacer(Modifier.height(7.dp))
                    OutlinedTextField(apiKey, onApiKey, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        textStyle = TextStyle(textDirection = TextDirection.Ltr), shape = optionShape,
                        label = { Text("مفتاح ${provider.label}") },
                        placeholder = { Text(provider.keyHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    Spacer(Modifier.height(7.dp))
                    OutlinedTextField(onlineModel, onOnlineModel, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        textStyle = TextStyle(textDirection = TextDirection.Ltr), shape = optionShape,
                        label = { Text("اسم الموديل") },
                        placeholder = { Text(provider.defaultModel) })
                    if (provider == Provider.CUSTOM || provider == Provider.CLOUDFLARE) {
                        Spacer(Modifier.height(7.dp))
                        OutlinedTextField(baseUrl, onBaseUrl, modifier = Modifier.fillMaxWidth(), singleLine = true,
                            textStyle = TextStyle(textDirection = TextDirection.Ltr), shape = optionShape,
                            label = { Text("عنوان المزوّد (Base URL)") })
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onSaveKey, enabled = apiKey.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()) { Text("احفظ إعدادات ${provider.label}") }
                }
            }
            Section("٠٢", "الموديلات المحلية") {
                if (localModels.isEmpty()) {
                    Text("مفيش موديل محلي متاح.", color = NovaPalette.dim, fontSize = 13.sp)
                } else {
                    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        localModels.forEach { name ->
                            Option(name, null, name == chosenModel, technical = true) { onChooseModel(name) }
                        }
                    }
                }
            }
            Section("٠٣", "الصوت", "الصوت اللي هتسمعه لما تضغط «اسمع».") {
                if (voices.isEmpty()) Text("مفيش أصوات متاحة.", color = NovaPalette.dim, fontSize = 13.sp)
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    voices.forEach { voice -> Option(voice.label, null, voice.id == selectedVoice) { onChooseVoice(voice.id) } }
                }
            }
            Section("٠٤", "مصادر الرد") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("الإجابة من الكتب", color = NovaPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("نوفا بتدوّر في المكتبة قبل ما ترد.", color = NovaPalette.dim, fontSize = 12.sp, lineHeight = 17.sp)
                        if (facts.books > 0) Text(corpusLine(facts), color = NovaPalette.gold, fontSize = 12.sp)
                    }
                    Switch(checked = booksOn, onCheckedChange = onBooksOn,
                        modifier = Modifier.semantics { contentDescription = "الإجابة من الكتب" })
                }
            }
            Section("٠٥", "الأدوات", "لما تشتغل، نوفا تقرا وتكتب في مساحة عملها بنفسها، خطوة ورا خطوة.") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("وضع الأدوات", color = NovaPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("نوفا تاخد خطوات بدل رد واحد. القراءة بس دلوقتي، والكتابة بتستنى موافقة.", color = NovaPalette.dim, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    Switch(checked = agentOn, onCheckedChange = onAgentOn,
                        modifier = Modifier.semantics { contentDescription = "وضع الأدوات" })
                }
            }
            Section("٠٦", "الصلاحيات", "شيزوكو والمايك، وكل خيار فيهم بيشتغل.") {
                ActionTile("الصلاحيات", "شيزوكو · الاقتران اللاسلكي · المايك", onAccess)
            }
            Section("٠٧", "عن نوفا") {
                ActionTile("التشخيص", "حالة التشغيل وسجل الأحداث", onDiagnostics)
                Spacer(Modifier.height(6.dp))
                ActionTile("تراخيص الصوت", "", onLicenses)
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun Option(label: String, detail: String?, selected: Boolean, technical: Boolean = false,
                   enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(optionShape)
        .background(if (selected) NovaPalette.goldWash else NovaPalette.ink)
        .border(1.dp, if (selected) NovaPalette.goldDim else NovaPalette.line, optionShape)
        .selectable(selected = selected, role = Role.RadioButton, enabled = enabled, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(17.dp).border(1.dp, if (selected) NovaPalette.gold else NovaPalette.dim, CircleShape),
            contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(7.dp).clip(CircleShape).background(NovaPalette.gold))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = when {
                    selected -> NovaPalette.gold
                    enabled -> NovaPalette.text
                    else -> NovaPalette.dim
                }, fontSize = 14.sp, lineHeight = 19.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                style = TextStyle(textDirection = if (technical) TextDirection.Ltr else TextDirection.Content))
            if (detail != null) Text(detail, color = NovaPalette.dim, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
fun DiagnosticsScreen(model: String, engine: String, provider: String, ram: String, facts: CorpusFacts,
                      lastError: String?, log: List<DiagEvent>, onClear: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { NovaHeader("حالة التشغيل", "التشخيص", "حالة الموديل والذاكرة وسجل الأحداث.") }
        item {
            Panel(Modifier.padding(horizontal = 16.dp)) {
                Text(if (lastError == null) "مفيش خطأ مسجّل" else "آخر خطأ", color = if (lastError == null) NovaPalette.ok else NovaPalette.danger,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (lastError != null) Text(lastError, color = NovaPalette.danger, fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(8.dp))
                Hairline()
                FactRow("الموديل", model)
                FactRow("المحرك", engine)
                FactRow("المزوّد", provider)
                FactRow("الذاكرة", ram)
                FactRow("الكتب", if (facts.books > 0) corpusLine(facts) else "بتتجهّز")
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("سجل الأحداث", modifier = Modifier.weight(1f), color = NovaPalette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onClear, enabled = log.isNotEmpty()) { Text("امسح السجل") }
            }
            if (log.isEmpty()) Text("مفيش أحداث مسجّلة.", color = NovaPalette.dim, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
        }
        items(log) { event ->
            Panel(Modifier.padding(horizontal = 16.dp)) {
                Text(event.clock(), color = NovaPalette.gold, fontSize = 11.sp)
                Text("${event.tag}: ${event.text}", color = NovaPalette.dim, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

private fun corpusLine(facts: CorpusFacts) = "الكتب: ${facts.books} · المقاطع: ${facts.passages}"

@Composable
private fun FactRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(key, color = NovaPalette.gold, fontSize = 12.sp, modifier = Modifier.width(67.dp))
        Text(value, color = NovaPalette.text, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun NovaStateCard(
    label: String, title: String, detail: String?, modifier: Modifier = Modifier,
    alert: Boolean = false, motion: Boolean = false, footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Panel(modifier) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (motion) NovaOrbit(Modifier.size(91.dp)) else NovaMark(Modifier.size(57.dp))
            val accent = if (alert) NovaPalette.danger else NovaPalette.gold
            Text(label, color = accent, style = NovaType.overline, textAlign = TextAlign.Center)
            Text(title, color = NovaPalette.text, style = NovaType.section, textAlign = TextAlign.Center)
            if (detail != null) Text(detail, color = NovaPalette.dim, style = NovaType.body, textAlign = TextAlign.Center)
            if (footer != null) footer()
        }
    }
}

@Composable
fun ModelInstallScreen(
    done: Long,
    total: Long,
    error: String?,
    ask: Boolean,
    canDownload: Boolean,
    onRetry: () -> Unit,
    onPickFile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
    val offline = error == ModelDownloader.OFFLINE
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(NovaPalette.goldWash, NovaPalette.ink)))
        .padding(22.dp), contentAlignment = Alignment.Center) {
        NovaStateCard(
            "الموديل المحلي",
            when {
                error == null && ask -> "الموديل بينزّل مرة واحدة"
                error == null -> "بنزّل الموديل مرة واحدة"
                offline -> "مفيش إنترنت"
                else -> "التنزيل وقف"
            },
            when {
                error == null && ask ->
                    "التطبيق مش شايل الموديل. حجمه ٤٩١ ميجا، وبينزّل مرة واحدة وبيفضل على الجهاز، ومش هينزّل تاني."
                error == null -> "التنزيل بيكمّل من مكانه لو قفلت التطبيق."
                offline -> "اتصل بالإنترنت وجرّب تاني، أو اختار ملف الموديل من الجهاز."
                else -> error
            },
            alert = error != null, motion = error == null) {
            if (error == null && !ask) {
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(NovaPalette.ink)) {
                    Box(Modifier.fillMaxWidth(percent / 100f).height(7.dp).background(
                        Brush.horizontalGradient(listOf(NovaPalette.bronze, NovaPalette.gold))))
                }
                Text("${done / (1024 * 1024)} من ${total / (1024 * 1024)} ميجا · $percent%",
                    color = NovaPalette.gold, style = NovaType.overline, textAlign = TextAlign.Center)
            } else {
                if (canDownload) {
                    Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                        Text(if (ask) "نزّل الموديل (٤٩١ ميجا)" else "جرّب التنزيل تاني")
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Button(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) { Text("اختار ملف من الجهاز") }
                Spacer(Modifier.height(6.dp))
                Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("إعدادات النظام") }
            }
        }
    }
}
