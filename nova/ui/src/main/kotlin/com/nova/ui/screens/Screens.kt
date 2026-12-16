package com.nova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nova.core.CorpusFacts
import com.nova.core.DiagEvent
import com.nova.core.Passage
import com.nova.core.VoiceEntry
import com.nova.ui.providers.ProviderMode

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NovaPalette.surface)
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun Header(title: String, hint: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp)) {
        Text(title, color = NovaPalette.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Text(hint, color = NovaPalette.dim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Label(text: String, tone: Int = 0) {
    Text(
        text = text,
        color = when (tone) {
            1 -> NovaPalette.gold
            2 -> NovaPalette.danger
            else -> NovaPalette.dim
        },
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(NovaPalette.line))
}

@Composable
fun HomeScreen(
    headline: String,
    modelLine: String,
    providerLine: String,
    facts: CorpusFacts,
    onChat: () -> Unit,
    onBooks: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 34.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(NovaPalette.surfaceHi),
                contentAlignment = Alignment.Center,
            ) {
                Text("ن", color = NovaPalette.gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Text("نوفا", color = NovaPalette.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(headline, color = NovaPalette.dim, fontSize = 14.sp, textAlign = TextAlign.Center)
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                Column {
                    Label("الموديل")
                    Spacer(Modifier.height(4.dp))
                    Text(modelLine, color = NovaPalette.text, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    Label("المزوّد")
                    Spacer(Modifier.height(4.dp))
                    Text(providerLine, color = NovaPalette.text, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    Label("الكتب جوّه التطبيق")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (facts.books > 0) "${facts.books} كتاب · ${facts.passages} مقطع" else "بتتجهّز",
                        color = NovaPalette.text,
                        fontSize = 15.sp,
                    )
                }
            }

            ActionTile("ابدأ الشات", "اسأل ونوفا ترد من الموديل اللي على الجهاز", onChat)
            ActionTile("اسأل الكتب", "بحث في النص الكامل للكتب اللي جوّه التطبيق", onBooks)
            ActionTile("الإعدادات", "المزوّد، المفتاح، الموديلات، الصوت", onSettings)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ActionTile(title: String, hint: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NovaPalette.surfaceHi)
            .clickable { onClick() }
            .padding(16.dp),
    ) {
        Column {
            Text(title, color = NovaPalette.gold, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(hint, color = NovaPalette.dim, fontSize = 13.sp)
        }
    }
}

@Composable
fun BooksScreen(
    facts: CorpusFacts,
    titles: List<String>,
    onSearch: (String) -> List<Passage>,
    onAsk: (Passage) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Passage>()) }
    var searched by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Header(
            "الكتب",
            if (facts.books > 0) "${facts.books} كتاب · ${facts.passages} مقطع · النص كامل جوّه التطبيق" else "الكتب بتتجهّز",
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("ابحث في الكتب") },
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    results = onSearch(query)
                    searched = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = NovaPalette.gold, contentColor = NovaPalette.ink),
            ) { Text("ابحث") }
        }
        Spacer(Modifier.height(8.dp))
        if (searched && results.isEmpty()) {
            Text(
                "مفيش نتيجة للبحث ده.",
                color = NovaPalette.dim,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            items(results) { passage ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(NovaPalette.surface)
                        .clickable { onAsk(passage) }
                        .padding(14.dp),
                ) {
                    Label(passage.bookTitle + (passage.heading?.let { " · $it" } ?: ""), tone = 1)
                    Spacer(Modifier.height(6.dp))
                    Text(passage.text.take(320), color = NovaPalette.text, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Label("اضغط عشان تسأل نوفا من المقطع ده")
                }
            }
            if (results.isEmpty() && titles.isNotEmpty()) {
                item {
                    Column(Modifier.padding(vertical = 10.dp)) {
                        Label("الكتب الموجودة")
                        Spacer(Modifier.height(8.dp))
                        titles.forEach { title ->
                            Text("· $title", color = NovaPalette.dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    mode: ProviderMode,
    onMode: (ProviderMode) -> Unit,
    apiKey: String,
    onApiKey: (String) -> Unit,
    onSaveKey: () -> Unit,
    onlineModel: String,
    onOnlineModel: (String) -> Unit,
    localModels: List<String>,
    chosenModel: String?,
    onChooseModel: (String) -> Unit,
    voices: List<VoiceEntry>,
    selectedVoice: String?,
    onChooseVoice: (String) -> Unit,
    booksOn: Boolean,
    onBooksOn: (Boolean) -> Unit,
    facts: CorpusFacts,
    onDiagnostics: () -> Unit,
    onLicenses: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("الإعدادات", "كل حاجة هنا بتشتغل، ومفيش زرار من غير وظيفة")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

            Panel {
                Column {
                    Label("المزوّد", tone = 1)
                    Spacer(Modifier.height(8.dp))
                    ProviderRow("الموديل المحلي (على الجهاز)", mode == ProviderMode.LOCAL) { onMode(ProviderMode.LOCAL) }
                    ProviderRow("أونلاين (Gemini)", mode == ProviderMode.ONLINE) { onMode(ProviderMode.ONLINE) }
                    if (mode == ProviderMode.ONLINE) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = onApiKey,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("مفتاح API") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = onlineModel,
                            onValueChange = onOnlineModel,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("اسم الموديل") },
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onSaveKey,
                            colors = ButtonDefaults.buttonColors(containerColor = NovaPalette.gold, contentColor = NovaPalette.ink),
                        ) { Text("حفظ وتبديل للمزوّد الأونلاين") }
                    }
                }
            }

            Panel {
                Column {
                    Label("الموديلات المحلية", tone = 1)
                    Spacer(Modifier.height(6.dp))
                    if (localModels.isEmpty()) {
                        Text("مفيش موديل محلي متاح.", color = NovaPalette.dim, fontSize = 13.sp)
                    }
                    localModels.forEach { name ->
                        ProviderRow(name, name == chosenModel) { onChooseModel(name) }
                    }
                }
            }

            Panel {
                Column {
                    Label("الصوت", tone = 1)
                    Spacer(Modifier.height(6.dp))
                    voices.forEach { voice ->
                        ProviderRow(voice.label, voice.id == selectedVoice) { onChooseVoice(voice.id) }
                    }
                }
            }

            Panel {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Label("الإجابة من الكتب", tone = 1)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (facts.books > 0) "نوفا تدوّر في ${facts.passages} مقطع قبل ما ترد" else "الكتب بتتجهّز",
                                color = NovaPalette.dim,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = booksOn,
                            onCheckedChange = onBooksOn,
                            colors = SwitchDefaults.colors(checkedThumbColor = NovaPalette.ink, checkedTrackColor = NovaPalette.gold),
                        )
                    }
                }
            }

            Panel {
                Column {
                    TextButton(onClick = onDiagnostics) { Text("التشخيص", color = NovaPalette.gold) }
                    Hairline()
                    TextButton(onClick = onLicenses) { Text("تراخيص الصوت", color = NovaPalette.gold) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ProviderRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = NovaPalette.gold, unselectedColor = NovaPalette.dim),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, color = if (selected) NovaPalette.text else NovaPalette.dim, fontSize = 14.sp)
    }
}

@Composable
fun DiagnosticsScreen(
    model: String,
    engine: String,
    provider: String,
    ram: String,
    facts: CorpusFacts,
    lastError: String?,
    log: List<DiagEvent>,
    onClear: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Header("التشخيص", "اللي مكتوب هنا هو اللي حصل فعلاً")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FactRow("الموديل", model)
            FactRow("المحرك", engine)
            FactRow("المزوّد", provider)
            FactRow("الرام", ram)
            FactRow("الكتب", if (facts.books > 0) "${facts.books} كتاب · ${facts.passages} مقطع" else "بتتجهّز")
            FactRow("آخر خطأ", lastError ?: "مفيش")
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onClear) { Text("امسح السجل", color = NovaPalette.gold) }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            items(log) { event ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(event.clock(), color = NovaPalette.goldDim, fontSize = 11.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("${event.tag}: ${event.text}", color = NovaPalette.dim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun FactRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(key, color = NovaPalette.dim, fontSize = 13.sp, modifier = Modifier.width(96.dp))
        Text(value, color = NovaPalette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

/** The one screen that stands between a fresh install and a working chat. */
@Composable
fun ModelInstallScreen(done: Long, total: Long, error: String?, onRetry: () -> Unit) {
    val percent = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else 0
    Column(
        Modifier.fillMaxSize().background(NovaPalette.ink).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(NovaPalette.surfaceHi),
            contentAlignment = Alignment.Center,
        ) {
            Text("ن", color = NovaPalette.gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(18.dp))
        if (error == null) {
            Text("بنزّل الموديل مرة واحدة", color = NovaPalette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "${done / (1024 * 1024)} من ${total / (1024 * 1024)} ميجا · $percent%",
                color = NovaPalette.dim,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(NovaPalette.surfaceHi),
            ) {
                Box(
                    Modifier.fillMaxWidth(percent / 100f).height(6.dp)
                        .clip(RoundedCornerShape(3.dp)).background(NovaPalette.gold),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "التنزيل بيكمّل من حيث وقف لو التطبيق اتقفل. مش هيتطلب منك حاجة بعد كده.",
                color = NovaPalette.dim,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(error, color = NovaPalette.danger, fontSize = 16.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                if (done > 0) "اتنزّل ${done / (1024 * 1024)} ميجا لحد دلوقتي، وهيكمّل من هنا." else "الموديل بيتنزّل مرة واحدة بس.",
                color = NovaPalette.dim,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = NovaPalette.gold, contentColor = NovaPalette.ink),
            ) { Text("جرّب تاني") }
        }
    }
}
