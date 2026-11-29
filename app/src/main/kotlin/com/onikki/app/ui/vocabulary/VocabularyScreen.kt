package com.onikki.app.ui.vocabulary

import com.onikki.app.data.local.QuestionType
import com.onikki.app.domain.vocab.EnglishDictionary
import com.onikki.app.ui.dayreview.ApiKeySheet
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.db.entity.VocabWord
import com.onikki.app.data.local.ChallengeDirection
import com.onikki.app.data.local.ChallengeMode
import com.onikki.app.data.local.ChallengeSettings
import com.onikki.app.data.local.ChallengeSettingsStore
import com.onikki.app.domain.screentime.VocabChallenge
import com.onikki.app.ui.components.AddFab
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiCard
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.components.SheetActions
import com.onikki.app.ui.components.SheetErrorText
import com.onikki.app.ui.components.SheetFieldLabel
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted

@Composable
fun VocabularyRoute(onBack: () -> Unit) {
    val viewModel: VocabularyViewModel = viewModel()
    val state by viewModel.uiState.collectAsState()
    BackHandler(onBack = onBack)
    VocabularyScreen(state = state, viewModel = viewModel, onBack = onBack)
}

/** Challenge settings on top, then the two-column English | O'zbekcha word table. */
@Composable
private fun VocabularyScreen(state: VocabularyUiState, viewModel: VocabularyViewModel, onBack: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    var editing by remember { mutableStateOf<VocabWord?>(null) }
    var adding by remember { mutableStateOf(false) }
    var bulk by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var popularMessage by remember { mutableStateOf<String?>(null) }

    val visible = state.words.filter {
        query.isBlank() || it.english.contains(query.trim(), true) || it.uzbek.contains(query.trim(), true)
    }

    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SubScreenHeader(title = "So'z yodlash", onBack = onBack) }
            item { ChallengeSettingsCard(state.settings, viewModel::updateSettings) }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        text = "So'zlar · ${state.words.size} ta",
                        color = colors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.dictionaryReady) {
                        Text(
                            text = "+ 20 ommabop",
                            color = colors.accent,
                            fontSize = 13.sp,
                            fontFamily = OnIkkiFontFamily,
                            modifier = Modifier
                                .clickable { viewModel.addPopular(20) { n -> popularMessage = if (n == 0) "Ro'yxatda hamma ommabop so'zlar bor" else "$n ta yangi so'z qo'shildi" } }
                                .padding(4.dp)
                        )
                    }
                    Text(
                        text = "Ko'p qo'shish",
                        color = colors.accent,
                        fontSize = 13.sp,
                        fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.clickable { bulk = true }.padding(4.dp)
                    )
                }
            }
            popularMessage?.let { msg ->
                item { Text(text = msg, color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily) }
            }
            if (state.isLoaded && state.words.isEmpty()) {
                item {
                    OnIkkiCard(modifier = Modifier.fillMaxWidth(), gap = 8.dp) {
                        Text(
                            text = "Hali so'z yo'q. O'zingiz qo'shing (inglizchasini yozsangiz, tarjimasi o'zi chiqadi) yoki tayyor so'zlar bilan boshlang.",
                            color = colors.text.muted(0.65f),
                            fontSize = 13.sp,
                            fontFamily = OnIkkiFontFamily
                        )
                        OnIkkiButton(
                            text = "Namuna so'zlarni qo'shish",
                            onClick = { viewModel.addPairs(VocabChallenge.STARTER_WORDS) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else if (state.words.size > 8) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Qidirish") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (state.words.isNotEmpty()) {
                item { WordTableHeader() }
            }
            items(visible, key = { it.id }) { word -> WordRow(word, onClick = { editing = word }) }
        }
        AddFab(onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 16.dp))
    }

    if (adding || editing != null) {
        WordSheet(
            viewModel = viewModel,
            word = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { en, uz, hook, root ->
                viewModel.saveWord(editing, en, uz, hook, root)
                // Adding stays open for the next word; editing closes.
                if (editing != null) editing = null
            },
            onDelete = { editing?.let(viewModel::deleteWord); editing = null }
        )
    }
    if (bulk) {
        BulkSheet(onDismiss = { bulk = false }, onAdd = { items -> viewModel.addImported(items) { bulk = false } })
    }
}

@Composable
private fun ChallengeSettingsCard(settings: ChallengeSettings, update: ((ChallengeSettings) -> ChallengeSettings) -> Unit) {
    val colors = LocalOnIkkiColors.current
    var phrase by remember(settings.phrase) { mutableStateOf(settings.phrase) }
    OnIkkiCard(modifier = Modifier.fillMaxWidth(), gap = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { update { it.copy(enabled = !it.enabled) } }) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Ilova ochish sharti", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                Text(
                    text = if (settings.enabled) "Yoqilgan" else "O'chiq — hech bir ilova so'z so'ramaydi",
                    color = colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            Switch(checked = settings.enabled, onCheckedChange = { on -> update { it.copy(enabled = on) } })
        }
        if (!settings.enabled) return@OnIkkiCard

        SheetFieldLabel("Usul")
        ChipRow(ChallengeMode.entries.map { it to it.label }, settings.mode) { mode -> update { it.copy(mode = mode) } }

        if (settings.mode == ChallengeMode.WORDS) {
            SheetFieldLabel("Ochish uchun nechta to'g'ri javob")
            ChipRow(ChallengeSettings.WORD_COUNT_OPTIONS.map { it to "$it ta" }, settings.wordCount) { n -> update { it.copy(wordCount = n) } }
            SheetFieldLabel("Savol turi")
            ChipRow(QuestionType.entries.map { it to it.label }, settings.questionType) { t -> update { it.copy(questionType = t) } }
            Text(
                text = when (settings.questionType) {
                    QuestionType.TYPE -> "O'zbekchasi ko'rsatiladi, inglizchasini katakchalarga yozasiz; bitta harf xatosi kechiriladi."
                    QuestionType.CHOICE -> "O'zbekchasiga qarab 4 ta inglizcha variantdan tanlaysiz."
                    QuestionType.LISTEN -> "Telefon so'zni inglizcha aytadi, siz ma'nosini tanlaysiz."
                    QuestionType.MIXED -> "Yozish, tanlash va tinglash aralash keladi."
                } + " Avval muddati kelgan so'zlar so'raladi, kamida bittasi albatta yozish bo'ladi; javoblar O'rganish jadvaliga yoziladi.",
                color = colors.text.muted(0.5f),
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )

        } else {
            OutlinedTextField(
                value = phrase,
                onValueChange = { phrase = it },
                label = { Text("Yoziladigan matn") },
                modifier = Modifier.fillMaxWidth()
            )
            if (phrase != settings.phrase && phrase.isNotBlank()) {
                OnIkkiButton(text = "Matnni saqlash", onClick = { update { it.copy(phrase = phrase.trim()) } })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp).clickable { update { it.copy(chainEnabled = !it.chainEnabled) } }) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "🔗 So'z zanjiri savollari", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                Text(
                    text = if (settings.chainEnabled) "\"…dan keyin qaysi so'z?\", \"7-o'rinda nima?\", \"…nechanchi o'rinda?\""
                    else "O'chiq — zanjir tartibi so'ralmaydi",
                    color = colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            Switch(checked = settings.chainEnabled, onCheckedChange = { on -> update { it.copy(chainEnabled = on) } })
        }
        if (settings.chainEnabled) {
            SheetFieldLabel("Nechta zanjir savoli")
            ChipRow(ChallengeSettings.CHAIN_COUNT_OPTIONS.map { it to "$it ta" }, settings.chainCount) { n -> update { it.copy(chainCount = n) } }
            SheetFieldLabel("Qanday")
            ChipRow(listOf(false to "So'zlar bilan birga", true to "Faqat zanjir"), settings.chainOnly) { only -> update { it.copy(chainOnly = only) } }
            Text(
                text = (if (settings.chainOnly) "Faqat zanjir savollari so'raladi."
                else "Avval odatdagi vazifa, keyin zanjir savollari.") +
                    " Bugungacha chiqqan so'zlardan so'raladi, adashgan joylaringiz ko'proq keladi. Zanjirda 2 tadan kam so'z bo'lsa, odatdagi vazifa o'zi qoladi.",
                color = colors.text.muted(0.5f),
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp).clickable { update { it.copy(mathEnabled = !it.mathEnabled) } }) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "🧮 Xayolda hisoblash", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                Text(
                    text = if (settings.mathEnabled) "Masalan: ${com.onikki.app.domain.math.MentalMath.generate(settings.mathConfig, kotlin.random.Random(7)).text} = ?"
                    else "O'chiq — hisob masalasi so'ralmaydi",
                    color = colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            Switch(checked = settings.mathEnabled, onCheckedChange = { on -> update { it.copy(mathEnabled = on) } })
        }
        if (settings.mathEnabled) {
            SheetFieldLabel("Nechta masala yechish kerak")
            ChipRow(ChallengeSettings.MATH_COUNT_OPTIONS.map { it to "$it ta" }, settings.mathCount) { n -> update { it.copy(mathCount = n) } }
            SheetFieldLabel("Sonlar necha xonali")
            ChipRow(com.onikki.app.domain.math.MentalMath.DIGIT_OPTIONS.drop(1).map { it to "$it xonali" }, settings.mathDigits) { d -> update { it.copy(mathDigits = d) } }
            SheetFieldLabel("Nechta son qatnashadi")
            ChipRow(com.onikki.app.domain.math.MentalMath.TERM_OPTIONS.map { it to "$it ta" }, settings.mathTerms) { t -> update { it.copy(mathTerms = t) } }
            SheetFieldLabel("Amallar")
            ChipRow(com.onikki.app.domain.math.MathOps.entries.map { it to it.label }, settings.mathOps) { o -> update { it.copy(mathOps = o) } }
            SheetFieldLabel("Natija manfiy bo'lishi mumkinmi")
            ChipRow(listOf(true to "Ha (masalan −3663)", false to "Yo'q, doim musbat"), settings.mathNegative) { n -> update { it.copy(mathNegative = n) } }
            SheetFieldLabel("Qanday")
            ChipRow(listOf(false to "So'zlar bilan birga", true to "Faqat hisob"), settings.mathOnly) { only -> update { it.copy(mathOnly = only) } }
            Text(
                text = "Qog'oz va kalkulyatorsiz, xayolda yeching. Ilovani almashtirsangiz masala yangilanadi. Xato bo'lsa to'g'ri javob ko'rsatiladi va yangi masala beriladi.",
                color = colors.text.muted(0.5f),
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )
        }

        SheetFieldLabel("To'g'ri bajargach ilova qancha ochiq tursin")
        ChipRow(ChallengeSettings.GRACE_OPTIONS.map { it to if (it == 0) "Chiqquncha" else "$it daq" }, settings.graceMinutes) { g -> update { it.copy(graceMinutes = g) } }
        Text(
            text = if (settings.graceMinutes == 0) "Boshqa ilovaga yoki bosh ekranga o'tsangiz, qaytib kirganda yana so'raladi."
            else "Shu vaqt ichida chiqib qayta kirsangiz, qayta so'ralmaydi.",
            color = colors.text.muted(0.5f),
            fontSize = 11.sp,
            fontFamily = OnIkkiFontFamily
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { update { it.copy(unlockBlockedApps = !it.unlockBlockedApps) } }
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Bloklangan ilovani ham so'z bilan ochish", color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                Text(
                    text = "Qat'iy rejimdagi ilovalarga ta'sir qilmaydi",
                    color = colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            Switch(checked = settings.unlockBlockedApps, onCheckedChange = { on -> update { it.copy(unlockBlockedApps = on) } })
        }
        Text(
            text = "Qaysi ilova har ochilganda so'rashini Ilovalar nazorati > ilova > \"Ochishda so'z yodlash\"da tanlaysiz.",
            color = colors.text.muted(0.45f),
            fontSize = 11.sp,
            fontFamily = OnIkkiFontFamily
        )
    }
}

@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

@Composable
private fun WordTableHeader() {
    val colors = LocalOnIkkiColors.current
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Text(text = "ENGLISH", color = colors.accent, style = OnIkkiType.kicker, modifier = Modifier.weight(1f))
        Text(text = "O'ZBEKCHA", color = colors.accent, style = OnIkkiType.kicker, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun WordRow(word: VocabWord, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        gap = 2.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = word.english,
                color = colors.text,
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                text = word.uzbek,
                color = colors.text.muted(0.8f),
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        if (word.correctCount + word.wrongCount > 0) {
            Text(
                text = "✓ ${word.correctCount}  ✗ ${word.wrongCount}",
                color = colors.text.muted(0.4f),
                fontSize = 10.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
    }
}

/**
 * Add / edit a word. Typing English suggests words like a search box; picking one (or typing a known
 * word) fills in the Uzbek meaning. Words the built-in list doesn't know can be translated by AI.
 */
@Composable
private fun WordSheet(viewModel: VocabularyViewModel, word: VocabWord?, onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit, onDelete: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val speaker = rememberSpeaker()
    val translate by viewModel.translate.collectAsState()
    var english by remember(word?.id) { mutableStateOf(word?.english ?: "") }
    var uzbek by remember(word?.id) { mutableStateOf(word?.uzbek ?: "") }
    var mnemonic by remember(word?.id) { mutableStateOf(word?.mnemonic ?: "") }
    var familyRoot by remember(word?.id) { mutableStateOf(word?.familyRoot ?: "") }
    // Uzbek filled by us (not typed) may be replaced when the English changes.
    var autoFilled by remember(word?.id) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var savedCount by remember { mutableStateOf(0) }
    var showSuggestions by remember { mutableStateOf(true) }
    val suggestions = remember(english) { if (english.isBlank()) emptyList() else viewModel.suggest(english) }
    val known = remember(english) { viewModel.lookup(english) }
    val duplicate = word == null && english.isNotBlank() && viewModel.isInList(english)

    fun fill(en: String, uz: String) {
        english = en
        uzbek = uz
        autoFilled = true
        showSuggestions = false
        error = null
    }

    LaunchedEffect(known) {
        if (known != null && (uzbek.isBlank() || autoFilled)) {
            uzbek = known.uzbek
            autoFilled = true
        }
    }
    LaunchedEffect(translate) {
        val t = translate
        if (t is TranslateState.Done && EnglishDictionary.clean(t.english) == EnglishDictionary.clean(english) && (uzbek.isBlank() || autoFilled)) {
            uzbek = t.uzbek
            autoFilled = true
        }
    }
    DisposableEffect(Unit) { onDispose { viewModel.resetTranslate() } }

    OnIkkiSheet(title = if (word == null) "Yangi so'z" else "So'zni tahrirlash", onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = english,
                onValueChange = {
                    english = it
                    error = null
                    showSuggestions = true
                    if (autoFilled) uzbek = ""
                    viewModel.resetTranslate()
                },
                label = { Text("English") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f)
            )
            if (english.isNotBlank()) SpeakButton(speaker, english.trim())
        }
        if (duplicate) {
            Text(text = "Bu so'z ro'yxatingizda bor", color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        // Search-box style suggestions while typing.
        if (showSuggestions && suggestions.isNotEmpty() && !(suggestions.size == 1 && suggestions[0].english == EnglishDictionary.clean(english))) {
            Column(
                modifier = Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(12.dp)).padding(vertical = 4.dp)
            ) {
                suggestions.forEach { entry ->
                    val inList = viewModel.isInList(entry.english)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { fill(entry.english, entry.uzbek) }.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(text = entry.english, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily)
                        Text(
                            text = "  —  ${entry.uzbek}",
                            color = colors.text.muted(0.55f),
                            fontSize = 13.sp,
                            fontFamily = OnIkkiFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (inList) Text(text = "✓", color = colors.accent, fontSize = 13.sp)
                    }
                }
            }
        }
        OutlinedTextField(
            value = uzbek,
            onValueChange = { uzbek = it; autoFilled = false; error = null },
            label = { Text("O'zbekcha") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        when {
            known != null && autoFilled -> Text(text = "📖 Lug'atdan olindi — kerak bo'lsa tahrirlang", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            translate is TranslateState.Done && autoFilled -> Text(text = "✨ AI tarjimasi — tekshirib oling", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            translate is TranslateState.Loading -> Text(text = "✨ Tarjima qilinmoqda…", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            translate is TranslateState.Failed -> Text(text = (translate as TranslateState.Failed).message, color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            known == null && english.trim().length >= 2 && uzbek.isBlank() -> Text(
                text = "✨ Lug'atda yo'q — AI bilan tarjima qilish",
                color = colors.accent,
                fontSize = 13.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.clickable { viewModel.translateWithAi(english) }.padding(vertical = 4.dp)
            )
            else -> Text(
                text = "Bir nechta to'g'ri javob bo'lsa, vergul bilan yozing: \"katta, ulkan\" (katakchalar birinchisiga qarab chiziladi)",
                color = colors.text.muted(0.5f),
                fontSize = 12.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
        OutlinedTextField(
            value = mnemonic,
            onValueChange = { mnemonic = it.take(160) },
            label = { Text("Eslatma (ixtiyoriy): weather = w + eat + her") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = familyRoot,
            onValueChange = { familyRoot = it.take(40) },
            label = { Text("Ildiz so'z (oila, ixtiyoriy): dangerous → danger") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (word == null && savedCount > 0) {
            Text(text = "$savedCount ta so'z qo'shildi — keyingisini yozing", color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        SheetErrorText(error)
        SheetActions(
            onSave = {
                when {
                    english.isBlank() || uzbek.isBlank() -> error = "Ikkala ustunni ham to'ldiring"
                    duplicate -> error = "Bu so'z allaqachon bor"
                    else -> {
                        onSave(english, uzbek, mnemonic, familyRoot)
                        if (word == null) {
                            savedCount++
                            english = ""
                            uzbek = ""
                            mnemonic = ""
                            familyRoot = ""
                            autoFilled = false
                            viewModel.resetTranslate()
                        }
                    }
                }
            },
            onDelete = if (word != null) onDelete else null
        )
    }
    if (translate is TranslateState.NeedsKey) {
        ApiKeySheet(onDismiss = viewModel::resetTranslate, onSave = { key -> viewModel.saveApiKey(key, english) })
    }
}

@Composable
private fun BulkSheet(onDismiss: () -> Unit, onAdd: (List<com.onikki.app.domain.vocab.ImportedWord>) -> Unit) {
    var text by remember { mutableStateOf("") }
    val parsed = remember(text) { com.onikki.app.ui.learn.parseImport(text) }
    OnIkkiSheet(title = "Ko'p so'z qo'shish", onDismiss = onDismiss) {
        com.onikki.app.ui.learn.BulkImportBody(text, onText = { text = it })
        OnIkkiButton(
            text = "Qo'shish",
            onClick = { if (parsed.isNotEmpty()) onAdd(parsed) },
            modifier = Modifier.fillMaxWidth()
        )
        OnIkkiButton(text = "Bekor", onClick = onDismiss, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}
