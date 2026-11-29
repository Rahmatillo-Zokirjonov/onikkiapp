package com.onikki.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.onikki.app.data.db.AppDatabase
import com.onikki.app.data.db.entity.DebtDirection
import com.onikki.app.data.db.entity.DebtStatus
import com.onikki.app.data.db.entity.Goal
import com.onikki.app.data.db.entity.GoalKind
import com.onikki.app.data.db.entity.Transaction
import com.onikki.app.data.db.entity.TransactionType
import com.onikki.app.data.local.ApiKeyStore
import com.onikki.app.domain.ai.AiPlans
import com.onikki.app.domain.ai.CategorySuggestion
import com.onikki.app.domain.ai.ChatTurn
import com.onikki.app.domain.ai.ClaudeApiClient
import com.onikki.app.domain.ai.ClaudeResult
import com.onikki.app.domain.ai.GoalPlan
import com.onikki.app.domain.goals.GoalTree
import com.onikki.app.domain.screentime.UsageStatsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Outcome of any AI call, in the words the UI shows. */
sealed class AiOutcome<out T> {
    data class Ok<T>(val value: T) : AiOutcome<T>()
    data class Failed(val message: String) : AiOutcome<Nothing>()
    /** No key saved yet — the UI offers the key sheet instead of an error. */
    data object NoKey : AiOutcome<Nothing>()
    data object Offline : AiOutcome<Nothing>()
}

private val WEEKDAYS_UZ = listOf("dushanba", "seshanba", "chorshanba", "payshanba", "juma", "shanba", "yakshanba")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

private const val STYLE = """O'zbek tilida, lotin alifbosida yoz. Markdown ishlatma (yulduzcha, #, jadval yo'q) — oddiy matn, ro'yxat uchun "• " bilan boshlanadigan qatorlar.
Summalarni "1 250 000 so'm" ko'rinishida yoz. Faqat berilgan ma'lumotga tayan; ma'lumot yo'q bo'lsa, taxmin qilma — shuni ayt."""

private const val CHAT_SYSTEM = """Sen "On ikki" — foydalanuvchining shaxsiy hayot boshqaruv ilovasidagi yordamchisan.
Har bir savol bilan birga foydalanuvchining hozirgi holati yuboriladi: kun rejasi (bloklar, belgilar, haqiqiy vaqt, qilinmaganlik sabablari, "nima qilindi"), dars jadvali va uy vazifalari, vazifalar, odatlar, maqsadlar, moliya, ekran vaqti, ingliz tili va so'z zanjiri, harakat (qadam, joylar, harakatsizlik), qaydlar — javobni shu ma'lumotlarga asoslab ber; yo'q ma'lumotni o'ylab topma.
Qisqa va amaliy bo'l: odatda 2–6 jumla yoki 3–5 bandli ro'yxat. Aniq raqamlar va nomlarni keltir.
Ilova ichida biror narsani o'zing o'zgartira olmaysan; kerak bo'lsa, foydalanuvchi qaysi bo'limda nima qilishini ayt (Reja → Maqsadlar, Moliya, va h.k.).
$STYLE"""

private const val FINANCE_SYSTEM = """Sen "On ikki" ilovasidagi shaxsiy moliya tahlilchisisan. Foydalanuvchining shu oygi moliyaviy ma'lumoti beriladi.
Quyidagi tartibda qisqa tahlil yoz (jami 150 so'zdan oshmasin):
XULOSA: <oy qanday ketayotgani, 1–2 jumla>
• <eng katta xarajat yo'nalishi va o'tgan oyga nisbatan o'zgarish>
• <budjet yoki kutilayotgan to'lovlar bo'yicha ogohlantirish, bo'lsa>
• <jamg'arma/maqsad bo'yicha holat, bo'lsa>
MASLAHAT: <keyingi 7 kun uchun 2 ta aniq, raqamli maslahat, har biri yangi qatorda "• " bilan>
$STYLE"""

private const val GOAL_SYSTEM = """Sen "On ikki" ilovasida katta maqsadlarni reja qilishga yordam beruvchi murabbiysan.
Foydalanuvchi katta maqsadini beradi. Uni ketma-ket bajariladigan 3–6 ta bosqichga bo'l:
- har bir bosqich aniq, tekshirib bo'ladigan natija bo'lsin ("Ingliz tilini o'rganish" emas, "B1 darajadagi testdan 60% olish");
- raqam bilan o'lchanadigan bo'lsa measure=NUMBER, target va unit ber (masalan 20000000 va "so'm", 300 va "so'z"); aks holda measure=TASKS, target=0, unit="";
- deadline — bugundan keyin, maqsad muddatidan oshmasin, bosqichlar ketma-ket; muddat berilmagan bo'lsa real muddat qo'y;
- tasks — shu bosqich uchun 2–4 ta birinchi, kichik (1 kunda bajariladigan) qadam; birinchi bosqichnikilar ertadan boshlab qilinadi;
- advice — bitta qisqa jumla: nimadan boshlash kerakligi.
Foydalanuvchining moliyasi va boshqa maqsadlari ham beriladi — pul bosqichlarini real daromadga moslab qo'y.
Barcha matnlar o'zbek tilida, lotin alifbosida."""

private const val TOPIC_WORDS_SYSTEM = """You prepare vocabulary for an Uzbek student of English (level A2, aiming for B1).
Give exactly the requested number of useful English words or short phrases on the topic, common ones first,
none from the "avoid" list. Write ONE word per line in exactly this form and nothing else:
english | uzbek translation | short simple English example sentence
No numbering, no headings, no extra text."""

private const val WRITING_CHECK_SYSTEM = """Sen o'zbek talabaning inglizcha yozganini tekshiradigan ustozsan (daraja A2, maqsad B1).
Javobni o'zbek tilida yoz. Tuzilishi:
1) "Baho: N/10" — bitta qatorda.
2) "Xatolar:" — har xatoni alohida qatorda: noto'g'ri → to'g'ri (qisqa sabab). Katta harf, nuqta va "is" tushib qolishiga alohida e'tibor ber.
3) "Tuzatilgan matn:" — butun matnning to'g'ri varianti, inglizcha.
4) "Maslahat:" — 1–2 ta qisqa maslahat.
Topshiriqqa mos kelmasa, buni ham ayt."""

private const val GRAMMAR_QUIZ_SYSTEM = """You write a short multiple-choice grammar test for an Uzbek student of English (level A2).
Make exactly the requested number of questions on the given topic: a sentence with a gap (___) or a choice of the correct
sentence, four options, one right. Write ONE question per line in exactly this form and nothing else:
question | option A | option B | option C | option D | number of the right option (1-4)
No numbering, no headings, no explanations."""

private const val PACK_SYSTEM = """You prepare one day of study material for an Uzbek student of English (level A2). Be short and exact.
Write exactly these three sections, each starting with its header line, and nothing else:
### GRAMMAR
The rule in Uzbek (3-5 short lines), the form/pattern on one line, 6 English example sentences each followed by " — " and the Uzbek translation, then "Xatolar:" with 3 common mistakes as "wrong → right".
### SPEAKING
6 useful English phrases for the question (one per line), then "Namuna:" and a sample answer of 60-80 words (A2).
### WRITING
A model answer for the task (8-10 simple sentences, A2) using linking words, then "Linking words:" with 5 of them.
If a part is "-", write one line "—" under its header."""

private const val CHAIN_STORY_SYSTEM = """You write very short, simple English stories (A2–B1) for an Uzbek student who memorises a word list IN ORDER.
Use EVERY given word exactly once and in EXACTLY the given order (a natural form such as past tense or plural is fine).
Wrap each of those words in **double asterisks**; nothing else is bold. Make it vivid and easy to picture, about one short
sentence per word, no title. After the story write a line containing only --- and then the Uzbek translation of the story
(plain text, no asterisks)."""

private const val NOTE_SUMMARY_SYSTEM = """Sen "On ikki" ilovasidagi qaydlarni qisqartiruvchisan. Foydalanuvchining qaydini o'qib,
eng muhim fikrlarni 2–5 ta qisqa band qilib yoz (har biri "• " bilan). Qaydda bo'lmagan narsani qo'shma. Qayd tilida (odatda o'zbekcha, lotin) yoz.
Markdown ishlatma."""

private const val NOTE_TASKS_SYSTEM = """Sen qaydlardan bajariladigan ishlarni ajratib oluvchisan. Qayddagi har bir aniq harakatni alohida vazifa qil:
- title: qisqa, fe'l bilan ("Bankka borish", "Onamga qo'ng'iroq qilish"), qayd tilida;
- date: qaydda kun aytilgan bo'lsa YYYY-MM-DD ("ertaga", "juma" kabi so'zlarni bugungi sanadan hisobla), aks holda "";
- time: vaqt aytilgan bo'lsa HH:MM, aks holda "".
Faqat haqiqiy ishlarni ol; fikr, eslatma yoki ma'lumotni vazifa qilma. Hech narsa bo'lmasa, bo'sh ro'yxat qaytar."""

private const val TRANSLATE_SYSTEM = """Sen ingliz–o'zbek lug'atisan. Foydalanuvchi inglizcha so'z yoki ibora yuboradi.
Faqat uning o'zbekcha (lotin alifbosida) 1–3 ta eng asosiy ma'nosini vergul bilan ajratib yoz, boshqa hech narsa yozma.
Fe'llarni "-moq" shaklida yoz (masalan: o'qimoq). Misol: "run" → yugurmoq, chopmoq"""

private const val ORAL_SYSTEM = """Sen ingliz tili speaking imtihoni baholovchisisan. O'zbek o'quvchining savolga og'zaki javobi berilgan.
Matn ovozdan avtomatik aylantirilgan: tinish belgilari, bosh harflar va ovozni tanishdagi mayda xatolarni hisobga olma, faqat aytilgan so'zlar va gap tuzilishini bahola.
O'quvchining darajasiga mos talab qo'y (A1 dan C1 darajasini kutma).
- grammar, vocabulary, relevance (savolga javob bera oldimi), overall: 0–100;
- feedback: o'zbekcha (lotin), 2–4 jumla — nima yaxshi, nimani yaxshilash kerak, aniq va iliq;
- corrected: javobning to'g'rilangan, tabiiy inglizcha varianti (o'quvchining fikri saqlansin, darajaga mos);
- mistakes: eng muhim 0–5 ta grammatik yoki so'z xatosi: wrong — aytilgan qism, right — to'g'risi, why — o'zbekcha qisqa sabab."""

private const val PODCAST_SYSTEM = """Sen ingliz tili o'qituvchisi va podkast muallifisan. O'zbek o'quvchi uchun berilgan CEFR darajasida qisqa tinglash podkasti yoz.
- Mavzu: kundalik hayot, sayohat, ish, o'qish, sog'liq, texnologiya, madaniyat — qiziqarli va real; ism va joylar O'zbekistonga yaqin bo'lsa yaxshi.
- Ko'rinishi: yoki bitta hikoyachi (speaker = ""), yoki ikki kishi suhbati (speaker "A" va "B"). lines — har biri 1–2 gap.
- Uzunlik berilgan so'z soniga mos bo'lsin; grammatika va so'zlar darajaga mos.
- questions: aynan 6 ta, matn tartibida: 2–3 ta "choice" (aynan 4 variant, answer_index 0 dan), 2 ta "true_false" (answer_index: 0 = True, 1 = False), 1–2 ta "short" (javobi matndagi 1–3 so'z; accepted — matnda yozilganidek va boshqa qabul qilinadigan variantlar, raqam bo'lsa ham so'z, ham raqam).
- line — javob turgan lines elementining raqami (0 dan). Har bir javob aynan shu qatorda bo'lishi shart; "short" javobi o'sha qatorda so'zma-so'z bo'lsin.
- Savollar inglizcha; title — inglizcha qisqa sarlavha; topic_uz — 1–3 so'zli o'zbekcha mavzu. Oddiy apostrof (') ishlat."""

private const val GRAMMAR_SYSTEM = """Sen ingliz tili o'qituvchisisan. O'zbek o'quvchi uchun berilgan grammatika mavzusi bo'yicha aynan 10 ta mashq yoz:
3 ta "test", 3 ta "gap", 2 ta "fix", 2 ta "transform". Faqat shu mavzuni tekshirsin, so'zlar darajaga mos, gaplar qisqa va tabiiy, har biri boshqacha.
- test: prompt — bitta bo'sh joyi "___" bo'lgan gap; options — aynan 4 ta har xil variant (bittasi to'g'ri, qolganlari shu mavzudagi odatiy xatolar); answer_index — to'g'risining raqami (0 dan); answers — [].
- gap: prompt — "___" li gap; instruction — qavsdagi yordamchi so'z (masalan fe'lning 1-shakli) yoki ""; answers — bo'sh joyga tushadigan so'z(lar), qabul qilinadigan barcha variantlar (masalan "have seen", "'ve seen").
- fix: prompt — bitta grammatik xatosi bor gap; answers — to'g'rilangan to'liq gap(lar).
- transform: instruction — o'zbekcha qisqa topshiriq (masalan "Inkor qiling", "Majhulga aylantiring"); prompt — asl gap; answers — to'liq natija gap(lar), qisqartmali va qisqartmasiz variantlari bilan.
- why: o'zbekcha (lotin), 3–10 so'z, nega shunday.
Oddiy apostrof (') ishlat. options va answers'da faqat inglizcha matn bo'lsin."""

private const val SENTENCE_SYSTEM = """Sen ingliz tili o'qituvchisisan. O'zbek o'quvchi berilgan so'zni ishlatib inglizcha gap yozdi. Uni tekshir:
- uses_word: so'z (yoki uning shakli: -s, -ed, -ing, V2, V3) gapda berilgan ma'noda ishlatilganmi;
- correct: gap grammatik va ma'no jihatdan to'g'ri va tabiiymi (kichik tinish belgisi yoki bosh harf xatolari hisob emas);
- minor: correct=false bo'lsa, xato kichikmi (bitta artikl, predlog yoki qo'shimcha);
- corrected: gapning to'g'rilangan varianti (to'g'ri bo'lsa, o'zi);
- explanation: o'zbekcha (lotin), 1–2 jumla: nima xato va nega, yoki to'g'ri bo'lsa qisqa maqtov."""

private const val LISTENING_SYSTEM = """Sen ingliz tili o'qituvchisisan. O'zbek o'quvchi uchun berilgan CEFR darajasida qisqa tinglash matni yoz.
- 5–8 ta gap, kundalik va qiziqarli mavzu, tabiiy ingliz tili, darajaga mos grammatika va so'zlar;
- berilgan so'zlardan 3–6 tasini tabiiy holda ishlat (mos kelmasa, majburlama);
- ism, raqam va qisqartmalar kam bo'lsin; oddiy tinish belgilari va oddiy apostrof (') ishlat;
- title: 2–4 so'zli inglizcha sarlavha; sentences: har bir gap alohida element."""

private const val CATEGORY_SYSTEM = """Sen bank SMS'laridan kelgan to'lovlarni toifalaysan. Har bir tranzaksiya uchun berilgan ro'yxatdan eng mos toifani tanla
va 1–3 so'zli qisqa izoh yoz (o'zbekcha, masalan "Supermarket", "Taksi", "Telefon to'lovi", "Do'stga o'tkazma").
Do'kon nomini bilsang, izohda uning turini yoz. Bilmasang, summaga va nomga qarab eng ehtimolli toifani tanla."""

/**
 * All Claude features in one place: the key/connectivity checks, a text snapshot of the user's data
 * that gives each request its context, and the four calls (chat, month analysis, goal plan, SMS categories).
 */
class AiRepository(private val context: Context, private val db: AppDatabase) {
    private val keyStore = ApiKeyStore(context)
    private val finance = FinanceRepository(
        db.transactionDao(), db.categoryBudgetDao(), db.debtDao(), db.savingsGoalDao(), db.accountDao(), db.plannedExpenseDao()
    )
    private val habits = HabitRepository(db.habitDao(), db.habitLogDao())

    suspend fun hasKey(): Boolean = !keyStore.activeKey.first().isNullOrBlank()

    suspend fun saveKey(key: String) = keyStore.saveAnyKey(key)

    /** A tiny request to check the key and the chosen model work; returns the model's reply. */
    suspend fun testConnection(): AiOutcome<String> = call { client ->
        client.sendMessage("Reply with one short friendly sentence in Uzbek.", "Salom! Ishlayapsanmi?", maxTokens = 1500).toOutcome { it.trim() }
    }

    private fun hasInternet(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private suspend fun <T> call(block: suspend (ClaudeApiClient) -> AiOutcome<T>): AiOutcome<T> {
        val client = keyStore.client() ?: return AiOutcome.NoKey
        if (!hasInternet()) return AiOutcome.Offline
        return block(client)
    }

    // ------------------------------------------------------------ features

    /** [history] oldest first, ending with the new user question; the live snapshot is attached to that last turn. */
    suspend fun chat(history: List<ChatTurn>): AiOutcome<String> = call { client ->
        val snapshot = snapshot(Section.entries.toSet())
        val turns = history.takeLast(MAX_CHAT_TURNS).dropWhile { !it.fromUser }.toMutableList()
        val last = turns.removeAt(turns.lastIndex)
        turns += ChatTurn(true, "[Hozirgi holatim]\n$snapshot\n\n[Savolim]\n${last.text}")
        client.send(CHAT_SYSTEM, turns, maxTokens = 6000, effort = "medium").toOutcome { it.trim() }
    }

    suspend fun analyzeMonth(): AiOutcome<String> = call { client ->
        client.sendMessage(FINANCE_SYSTEM, snapshot(setOf(Section.MONEY)), maxTokens = 6000).toOutcome { it.trim() }
    }

    suspend fun planGoal(goal: Goal): AiOutcome<GoalPlan> = call { client ->
        val today = LocalDate.now()
        val message = buildString {
            appendLine("Bugun: $today")
            appendLine("Katta maqsad: ${goal.title}")
            goal.area?.let { appendLine("Soha: ${it.label}") }
            goal.why?.let { appendLine("Nima uchun: $it") }
            appendLine("Muddat: ${goal.deadline ?: "berilmagan"}")
            if (goal.kind == GoalKind.NUMBER) appendLine("O'lchov: ${goal.current}/${goal.target} ${goal.unit.orEmpty()}")
            appendLine()
            append(snapshot(setOf(Section.GOALS, Section.MONEY)))
        }
        when (val r = client.send(GOAL_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 8000, effort = "medium", jsonSchema = AiPlans.goalPlanSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> AiPlans.parseGoalPlan(r.text, today, goal.deadline)?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI reja tuza olmadi, qayta urinib ko'ring")
        }
    }

    suspend fun suggestCategories(items: List<Transaction>, expense: List<String>, income: List<String>): AiOutcome<List<CategorySuggestion>> = call { client ->
        val batch = items.take(MAX_CATEGORY_BATCH)
        val categories = (expense + income).distinct()
        if (batch.isEmpty() || categories.isEmpty()) return@call AiOutcome.Ok(emptyList())
        val message = buildString {
            appendLine("Chiqim toifalari: ${expense.joinToString(", ")}")
            appendLine("Kirim toifalari: ${income.joinToString(", ")}")
            appendLine("Tranzaksiyalar (id | turi | summa | nomi | sana):")
            batch.forEach { tx ->
                appendLine("${tx.id} | ${if (tx.type == TransactionType.KIRIM) "kirim" else "chiqim"} | ${tx.amount} so'm | ${tx.merchant ?: "-"} | ${tx.date}")
            }
        }
        when (val r = client.send(CATEGORY_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 6000, jsonSchema = AiPlans.categorySchema(categories))) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> AiOutcome.Ok(AiPlans.parseCategories(r.text, batch.map { it.id }.toSet(), categories))
        }
    }

    /** English word/phrase → its 1–3 main Uzbek meanings, comma-separated (for words the built-in list lacks). */
    suspend fun translateWord(english: String): AiOutcome<String> = call { client ->
        client.sendMessage(TRANSLATE_SYSTEM, english.trim(), maxTokens = 2000).toOutcome { reply ->
            reply.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
                .removeSurrounding("\"").trimEnd('.').take(80)
        }
    }

    /** Rates a spoken (speech-recognised) answer to [prompt]. */
    suspend fun rateOral(prompt: com.onikki.app.domain.speaking.OralPrompt, transcript: String, seconds: Int, length: Int): AiOutcome<com.onikki.app.domain.speaking.OralResult> = call { client ->
        val message = "Daraja: ${prompt.level}\nSavol: ${prompt.question}\nGapirgan vaqti: $seconds soniya\nO'quvchining og'zaki javobi (ovozdan matnga aylantirilgan):\n$transcript"
        when (val r = client.send(ORAL_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 6000, jsonSchema = com.onikki.app.domain.ai.AiPlans.oralSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> com.onikki.app.domain.ai.AiPlans.parseOral(r.text, length)?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI javobini o'qib bo'lmadi")
        }
    }

    /** A [minutes]-long podcast at [level] with questions; [words] are ones the user is learning, [avoid] existing titles. */
    suspend fun writePodcast(level: String, minutes: Int, words: List<String>, avoid: List<String>): AiOutcome<com.onikki.app.domain.podcast.Podcast> = call { client ->
        val target = minutes * 125
        val message = buildString {
            appendLine("Daraja: $level")
            appendLine("Uzunlik: $minutes daqiqa — taxminan $target so'z (${target - 30}…${target + 30})")
            appendLine("O'quvchi o'rganayotgan so'zlar (2–5 tasini tabiiy ishlat): ${words.take(15).joinToString(", ").ifBlank { "-" }}")
            if (avoid.isNotEmpty()) appendLine("Bu mavzular bor, boshqasini tanla: ${avoid.take(30).joinToString("; ")}")
        }
        when (val r = client.send(PODCAST_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 14000, jsonSchema = com.onikki.app.domain.ai.AiPlans.podcastSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> com.onikki.app.domain.ai.AiPlans.parsePodcast(r.text, level, minutes)?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI javobini o'qib bo'lmadi")
        }
    }

    /** Ten new exercises on a grammar topic, avoiding [avoid] (prompts the user already has). */
    suspend fun writeGrammar(topic: com.onikki.app.domain.grammar.GrammarTopic, avoid: List<String>): AiOutcome<List<com.onikki.app.domain.grammar.GrammarExercise>> = call { client ->
        val message = buildString {
            appendLine("Daraja: ${topic.level}")
            appendLine("Mavzu: ${topic.title} (${topic.titleUz})")
            appendLine("Qoida: ${topic.formula}")
            appendLine("Tushuntirish:")
            appendLine(topic.explanation)
            if (avoid.isNotEmpty()) {
                appendLine()
                appendLine("Bu gaplar allaqachon bor, takrorlama:")
                avoid.take(40).forEach { appendLine("- $it") }
            }
        }
        when (val r = client.send(GRAMMAR_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 10000, jsonSchema = com.onikki.app.domain.ai.AiPlans.grammarSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> AiOutcome.Ok(com.onikki.app.domain.ai.AiPlans.parseGrammar(r.text, topic.id))
        }
    }

    /** Is [sentence] a correct English sentence that uses [english] (in any form) with its meaning? */
    suspend fun checkSentence(english: String, uzbek: String, sentence: String): AiOutcome<com.onikki.app.domain.vocab.SentenceVerdict> = call { client ->
        val message = "So'z: $english ($uzbek)\nO'quvchining gapi: $sentence"
        when (val r = client.send(SENTENCE_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 3000, jsonSchema = com.onikki.app.domain.ai.AiPlans.sentenceSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> com.onikki.app.domain.ai.AiPlans.parseSentence(r.text, sentence)?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI javobini o'qib bo'lmadi")
        }
    }

    /** A short listening text at [level], using some of [words] naturally. */
    suspend fun writeListening(level: String, words: List<String>): AiOutcome<Pair<String, List<String>>> = call { client ->
        val message = "Daraja: $level\nSo'zlar: ${words.take(15).joinToString(", ").ifBlank { "-" }}"
        when (val r = client.send(LISTENING_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 6000, jsonSchema = com.onikki.app.domain.ai.AiPlans.listeningSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> com.onikki.app.domain.ai.AiPlans.parseListening(r.text)?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI matn tuza olmadi, qayta urinib ko'ring")
        }
    }

    /** [count] words on [topic] for the day's vocabulary block, in the import format. */
    suspend fun writeTopicWords(topic: String, count: Int, avoid: List<String>): AiOutcome<List<com.onikki.app.domain.vocab.ImportedWord>> = call { client ->
        val message = "Topic: $topic\nNumber of words: $count\nAvoid: ${avoid.takeLast(80).joinToString(", ").ifBlank { "-" }}"
        when (val r = client.sendMessage(TOPIC_WORDS_SYSTEM, message, maxTokens = 4000)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> com.onikki.app.domain.vocab.VocabImport.parse(r.text).takeIf { it.isNotEmpty() }?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI so'zlarni tuza olmadi, qayta urinib ko'ring")
        }
    }

    /** [count] multiple-choice questions on the day's grammar [topic], for the evening test. */
    suspend fun grammarQuiz(topic: String, count: Int): AiOutcome<List<com.onikki.app.domain.plan.GrammarQ>> = call { client ->
        when (val r = client.sendMessage(GRAMMAR_QUIZ_SYSTEM, "Topic: $topic\nNumber of questions: $count", maxTokens = 3000)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> com.onikki.app.domain.plan.DayTest.parseGrammar(r.text).takeIf { it.isNotEmpty() }?.let { AiOutcome.Ok(it) }
                ?: AiOutcome.Failed("AI test tuza olmadi")
        }
    }

    /**
     * One day's prepared material in one short request (fewer tokens than three): the grammar rule with
     * examples, speaking phrases with a sample answer, and a model text for the writing task.
     */
    suspend fun preparePack(day: com.onikki.app.domain.plan.EnglishDay): AiOutcome<String> = call { client ->
        val message = buildString {
            append("Grammar topic: ").append(day.grammar.ifBlank { "-" }).append('\n')
            append("Speaking question: ").append(day.speaking.ifBlank { "-" }).append('\n')
            append("Writing task: ").append(day.writing.ifBlank { "-" })
        }
        client.sendMessage(PACK_SYSTEM, message, maxTokens = 4000).toOutcome { it.trim() }
    }

    /** Feedback on the day's writing: a mark, the mistakes, a corrected text (in Uzbek). */
    suspend fun checkWriting(task: String, text: String): AiOutcome<String> = call { client ->
        client.sendMessage(WRITING_CHECK_SYSTEM, "Topshiriq: ${task.ifBlank { "-" }}\n\nYozilgan matn:\n$text", maxTokens = 4000).toOutcome { it.trim() }
    }

    /** A story that uses [words] in their order (the chain method), with an Uzbek translation after "---". */
    suspend fun writeChainStory(words: List<String>): AiOutcome<String> = call { client ->
        client.sendMessage(CHAIN_STORY_SYSTEM, "Words in order: " + words.joinToString(", "), maxTokens = 4000).toOutcome { it.trim() }
    }

    suspend fun summarizeNote(title: String, content: String): AiOutcome<String> = call { client ->
        client.sendMessage(NOTE_SUMMARY_SYSTEM, "Sarlavha: ${title.ifBlank { "-" }}\n\n$content", maxTokens = 4000).toOutcome { it.trim() }
    }

    suspend fun extractTasks(title: String, content: String): AiOutcome<List<com.onikki.app.domain.ai.ExtractedTask>> = call { client ->
        val today = LocalDate.now()
        val message = "Bugun: $today (${WEEKDAYS_UZ[today.dayOfWeek.value - 1]})\nSarlavha: ${title.ifBlank { "-" }}\n\n$content"
        when (val r = client.send(NOTE_TASKS_SYSTEM, listOf(ChatTurn(true, message)), maxTokens = 5000, jsonSchema = AiPlans.noteTasksSchema)) {
            is ClaudeResult.Error -> AiOutcome.Failed(r.message)
            is ClaudeResult.Success -> AiOutcome.Ok(AiPlans.parseNoteTasks(r.text, today))
        }
    }

    /** A fresh IELTS listening test for [part] at [level] (optionally on the week's topic). */
    suspend fun ieltsListening(part: Int, level: String, topic: String?): AiOutcome<com.onikki.app.domain.ielts.ListeningTest> = call { client ->
        val ielts = com.onikki.app.domain.ielts.IeltsListening
        // Free models sometimes return broken JSON: one more try before giving up.
        var outcome: AiOutcome<com.onikki.app.domain.ielts.ListeningTest> = AiOutcome.Failed("Test noto'g'ri tuzildi")
        for (attempt in 1..2) {
            val r = client.send(
                "You write IELTS Listening practice material. Reply with JSON only.",
                listOf(ChatTurn(true, ielts.prompt(part, level, topic))),
                maxTokens = 6000,
                jsonSchema = ielts.SCHEMA
            )
            outcome = when (r) {
                is ClaudeResult.Success -> ielts.fromJson(r.text, part, level)?.let { AiOutcome.Ok(it) } ?: AiOutcome.Failed("Test noto'g'ri tuzildi (bu model JSON'ni buzdi — Claude Haiku yaxshiroq)")
                is ClaudeResult.Error -> return@call AiOutcome.Failed(r.message)
            }
            if (outcome is AiOutcome.Ok) break
        }
        outcome
    }

    private inline fun <T> ClaudeResult.toOutcome(map: (String) -> T): AiOutcome<T> = when (this) {
        is ClaudeResult.Success -> AiOutcome.Ok(map(text))
        is ClaudeResult.Error -> AiOutcome.Failed(message)
    }

    // ------------------------------------------------------------ snapshot

    /** Every part of the app the assistant can see (it gets all of them in the chat). */
    enum class Section { DAY, PLAN, HABITS, GOALS, MONEY, SCREEN, LEARN, NOTES, MOVE, TIMETABLE }

    /** Plain-text picture of the user's current state, read fresh from the database. */
    suspend fun snapshot(sections: Set<Section>): String = withContext(Dispatchers.IO) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        buildString {
            appendLine("Hozir: $today (${WEEKDAYS_UZ[today.dayOfWeek.value - 1]}), soat ${now.format(TIME)}")
            if (Section.DAY in sections) runCatching { day(today) }
            if (Section.TIMETABLE in sections) runCatching { timetable(today) }
            if (Section.PLAN in sections) plan(today)
            if (Section.HABITS in sections) habits(today)
            if (Section.GOALS in sections) goals(today)
            if (Section.MONEY in sections) money(today)
            if (Section.SCREEN in sections) screen(today)
            if (Section.LEARN in sections) runCatching { learn(today) }
            if (Section.MOVE in sections) runCatching { move(today) }
            if (Section.NOTES in sections) runCatching { notes() }
        }.trim()
    }

    /** The day's own plan (Excel / own week): each block with its mark, real time, why not done, notes. */
    private suspend fun StringBuilder.day(today: LocalDate) {
        val store = com.onikki.app.data.local.PlanStore(context)
        val plan = store.load() ?: return
        val items = store.itemsOn(plan, today)
        val marks = store.marks(today)
        val logs = store.workLogs(today)
        val reasons = store.reasons(today)
        val notes = store.workNotes(today)
        val now = System.currentTimeMillis()
        val countable = items.filter { !it.free }
        appendLine("\nKUN REJASI (bugun ${countable.count { marks[it.key] == com.onikki.app.domain.plan.Mark.DONE }}/${countable.size} blok bajarildi):")
        items.forEach { i ->
            val mark = when (marks[i.key]) {
                com.onikki.app.domain.plan.Mark.DONE -> "✓"
                com.onikki.app.domain.plan.Mark.PARTIAL -> "½"
                com.onikki.app.domain.plan.Mark.MISSED -> "✗"
                null -> "○"
            }
            val extra = listOfNotNull(
                logs[i.key]?.takeIf { it.started }?.let { "haqiqatda ${it.minutes(now)}/${i.minutes} daq" + if (it.running) " (hozir ketmoqda)" else "" },
                reasons[i.key]?.let { "sabab: $it" },
                notes[i.key]?.takeIf { it.isNotEmpty() }?.let { n -> "qilindi: " + n.joinToString("; ") { it.second } },
                "bo'sh vaqt".takeIf { i.free }
            )
            appendLine("• $mark ${i.start.format(TIME)}–${i.end.format(TIME)} ${i.title}" + if (extra.isEmpty()) "" else " — " + extra.joinToString(", "))
        }
        plan.englishOn(today)?.let { e ->
            appendLine("Bugungi ingliz dasturi (${e.week}-hafta): grammatika — ${e.grammar}; lug'at — ${e.vocab}; listening — ${e.listening}; reading — ${e.reading}; speaking — ${e.speaking}; writing — ${e.writing}")
        }
        val week = (1..6).map { store.result(today.minusDays(it.toLong())) }.filter { it.done != null || it.test != null }
        if (week.isNotEmpty()) appendLine("Oldingi kunlar (reja % / ingliz testi %): " + week.joinToString("; ") { "${it.date.dayOfMonth}: ${it.done ?: "-"}% / ${it.test ?: "-"}%" })
        val why = com.onikki.app.domain.plan.MissReasons.top((0..6).map { store.reasons(today.minusDays(it.toLong())) })
        if (why.isNotEmpty()) appendLine("Hafta davomida qilinmaganlik sabablari: " + why.joinToString("; ") { "${it.first} — ${it.second} marta" })
    }

    /** Classes today and homework waiting. */
    private suspend fun StringBuilder.timetable(today: LocalDate) {
        val lessons = com.onikki.app.domain.timetable.Timetable.on(db.timetableDao().observeAll().first(), today)
        if (lessons.isNotEmpty()) {
            appendLine("\nDARS JADVALI (bugun):")
            lessons.forEach { l -> appendLine("• ${l.start.format(TIME)}–${l.end.format(TIME)} ${l.title}${l.place?.let { " ($it)" }.orEmpty()}") }
        }
        val hw = db.homeworkDao().observePending().first()
        if (hw.isNotEmpty()) {
            appendLine("Uy vazifalari (${hw.size} ta):")
            hw.take(10).forEach { h -> appendLine("• ${h.subject}: ${h.title} — muddat ${h.dueAt.toLocalDate()} ${h.dueAt.toLocalTime().format(TIME)}") }
        }
    }

    /** English: words, reviews, streak, the 150-word chain. */
    private suspend fun StringBuilder.learn(today: LocalDate) {
        val words = db.vocabWordDao().observeInPathOrder().first()
        val days = db.vocabReviewDao().observeActiveDays().first()
        val due = words.count { com.onikki.app.domain.vocab.Srs.isDue(it, today) }
        val byStatus = words.groupingBy { it.status }.eachCount()
        val streak = com.onikki.app.domain.notes.Journal.streak(days.toSet(), today)
        appendLine("\nINGLIZ TILI: lug'atda ${words.size} so'z (" + byStatus.entries.joinToString(", ") { "${it.key.name.lowercase()}: ${it.value}" } + "), bugun takrorlash kutayotgan $due ta, mashq seriyasi $streak kun, bugun ${if (today in days) "mashq qilindi" else "hali mashq yo'q"}")
        val prefs = com.onikki.app.data.local.LearnPrefs(context)
        val start = prefs.chainStart()
        if (start != null) {
            val n = com.onikki.app.domain.vocab.WordChain.dayNumber(start, today)
            val rule = com.onikki.app.ui.learn.ChainWords.rule(prefs, start, today)
            appendLine("So'z zanjiri: $n-kun, bugun +${rule.newCount(n)} so'z, jami ${rule.reached(n)}/${prefs.chainGoal()} so'z, bugungi kun ${if (n in prefs.chainDone()) "bajarilgan" else "hali bajarilmagan"}")
        }
    }

    /** Movement today: steps, distance, places, sitting; the week's steps. */
    private suspend fun StringBuilder.move(today: LocalDate) {
        val store = com.onikki.app.data.local.MoveStore(context)
        val (pts, steps, beats) = store.day(today)
        if (pts.isEmpty() && steps.isEmpty()) return
        val d = com.onikki.app.domain.move.MovementAnalysis.analyse(pts, steps, until = System.currentTimeMillis(), beats = beats)
        val places = store.places()
        appendLine("\nHARAKAT (bugun): ${d.steps} qadam, ${"%.1f".format(d.meters / 1000)} km, faol yurish ${d.activeMinutes} daq, harakatsiz ${d.inactiveMinutes} daq (eng uzun ${d.longestInactive} daq)")
        com.onikki.app.domain.move.Places.totals(d.stays, places).take(5).forEach { t ->
            appendLine("• ${t.place?.name ?: "nomsiz joy"}: ${t.minutes} daq")
        }
        if (d.gaps.isNotEmpty()) appendLine("Yozilmagan vaqt: ${d.gaps.sumOf { (a, b) -> (b - a) / 60_000 }} daq (telefon ilovani to'xtatgan)")
        val week = (1..6).map { i -> today.minusDays(i.toLong()) to store.day(today.minusDays(i.toLong())).second.sumOf { it.steps } }.filter { it.second > 0 }
        if (week.isNotEmpty()) appendLine("Oldingi kunlar qadamlari: " + week.joinToString("; ") { "${it.first.dayOfMonth}: ${it.second}" })
    }

    /** The latest notes (locked ones stay private). */
    private suspend fun StringBuilder.notes() {
        val list = db.noteDao().observeAll().first().filter { it.deletedAt == null && !it.archived && !it.locked }
            .sortedWith(compareByDescending<com.onikki.app.data.db.entity.Note> { it.pinned }.thenByDescending { it.updatedAt })
        if (list.isEmpty()) return
        appendLine("\nQAYDLAR (oxirgilari, ${list.size} ta jami):")
        list.take(12).forEach { n ->
            val text = n.content.replace('\n', ' ').take(160)
            appendLine("• ${n.title.ifBlank { "(sarlavhasiz)" }}${if (n.pinned) " 📌" else ""}: $text")
        }
    }

    private suspend fun StringBuilder.plan(today: LocalDate) {
        val goalLabels = db.goalDao().observeAll().first().associate { it.id to it.title }
        val tasks = db.taskDao().observeByDate(today).first()
        appendLine("\nBUGUNGI VAZIFALAR (${tasks.count { it.isCompleted }}/${tasks.size} bajarildi):")
        if (tasks.isEmpty()) appendLine("• yo'q")
        tasks.take(20).forEach { t ->
            val goal = t.goalId?.let(goalLabels::get)?.let { " [maqsad: $it]" }.orEmpty()
            appendLine("• ${if (t.isCompleted) "✓" else "○"} ${t.time?.format(TIME)?.plus(" ").orEmpty()}${t.title}$goal")
        }
        val overdue = db.taskDao().observeOverdue(today).first()
        if (overdue.isNotEmpty()) appendLine("Kechikkan vazifalar: ${overdue.size} ta — ${overdue.take(5).joinToString("; ") { it.title }}")
        val tomorrow = db.taskDao().observeByDate(today.plusDays(1)).first()
        if (tomorrow.isNotEmpty()) appendLine("Ertaga: ${tomorrow.size} ta — ${tomorrow.take(8).joinToString("; ") { it.title }}")
    }

    private suspend fun StringBuilder.habits(today: LocalDate) {
        val stats = habits.observeStats(today).first()
        if (stats.isEmpty()) return
        appendLine("\nODATLAR:")
        stats.forEach { h ->
            val todayState = when {
                !h.isActiveToday -> "bugun rejada yo'q"
                h.isDoneToday -> "bugun bajarildi"
                else -> "bugun hali ${h.todayCount}/${h.target}"
            }
            appendLine("• ${h.habit.icon} ${h.habit.name}: $todayState, ketma-ket ${h.currentStreak} kun, 30 kunda ${(h.completionRate * 100).toInt()}%")
        }
    }

    private suspend fun StringBuilder.goals(today: LocalDate) {
        val goals = db.goalDao().observeAll().first()
        if (goals.isEmpty()) {
            appendLine("\nMAQSADLAR: hali qo'yilmagan")
            return
        }
        val counts = db.goalDao().observeTaskCounts().first().associate { it.goalId to (it.done to it.total) }
        val savings = db.savingsGoalDao().observeAll().first().associate { it.id to it.currentAmount }
        val tree = GoalTree.build(goals, counts, emptyMap(), savings, today)
        val active = tree.filter { !it.isDone }
        appendLine("\nMAQSADLAR (${active.size} ta faol, ${tree.size - active.size} ta erishilgan):")
        active.forEach { g ->
            val deadline = g.daysLeft?.let { if (it < 0) ", muddat ${-it} kun o'tgan" else ", $it kun qoldi" }.orEmpty()
            appendLine("• ${g.goal.title} (${g.goal.area?.label ?: "soha yo'q"}) — ${g.percent}%$deadline")
            if (g.stages.isNotEmpty()) appendLine("  bosqichlar: ${g.doneStages}/${g.stages.size} bajarilgan")
            g.activeStage?.let { s ->
                val measure = if (s.goal.kind == GoalKind.NUMBER) "${s.current}/${s.goal.target} ${s.goal.unit.orEmpty()}" else "${s.doneTasks}/${s.totalTasks} vazifa"
                appendLine("  hozirgi bosqich: ${s.goal.title} — ${s.percent}% ($measure)${s.perDayHint?.let { h -> ", $h" }.orEmpty()}")
            }
        }
    }

    private suspend fun StringBuilder.money(today: LocalDate) {
        val monthStart = today.withDayOfMonth(1)
        val prevStart = monthStart.minusMonths(1)
        val tx = db.transactionDao().observeSince(prevStart).first()
        val thisMonth = tx.filter { !it.date.isBefore(monthStart) }
        val lastMonth = tx.filter { it.date.isBefore(monthStart) }
        fun List<Transaction>.sum(type: TransactionType) = filter { it.type == type }.sumOf { it.amount }
        appendLine("\nMOLIYA (${monthStart}–$today, oyning ${today.dayOfMonth}/${today.lengthOfMonth()}-kuni):")
        appendLine("Kirim: ${thisMonth.sum(TransactionType.KIRIM)} so'm, chiqim: ${thisMonth.sum(TransactionType.CHIQIM)} so'm")
        appendLine("O'tgan oy jami: kirim ${lastMonth.sum(TransactionType.KIRIM)}, chiqim ${lastMonth.sum(TransactionType.CHIQIM)} so'm")

        val byCategory = db.transactionDao().observeExpenseByCategory(monthStart, today).first()
        val lastByCategory = lastMonth.filter { it.type == TransactionType.CHIQIM }.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
        if (byCategory.isNotEmpty()) {
            appendLine("Chiqim toifalar bo'yicha (bu oy / o'tgan oy):")
            byCategory.forEach { appendLine("• ${it.category}: ${it.total} / ${lastByCategory[it.category] ?: 0}") }
        }
        val spots = thisMonth.filter { it.type == TransactionType.CHIQIM }
            .groupBy { (it.note ?: it.merchant)?.trim()?.lowercase() }
            .filterKeys { !it.isNullOrBlank() }
            .map { (name, list) -> Triple(name!!, list.size, list.sumOf { it.amount }) }
            .sortedByDescending { it.third }
            .take(8)
        if (spots.isNotEmpty()) appendLine("Eng ko'p pul ketgan joylar/izohlar: ${spots.joinToString("; ") { "${it.first} (${it.second} marta, ${it.third})" }}")

        val budgets = finance.observeBudgetProgress(monthStart, today).first().filter { it.budget.monthlyLimit > 0 }
        if (budgets.isNotEmpty()) appendLine("Oylik budjetlar: ${budgets.joinToString("; ") { "${it.budget.category} ${it.spent}/${it.budget.monthlyLimit}" }}")
        val balances = finance.observeAccountBalances().first()
        if (balances.isNotEmpty()) appendLine("Hamyonlar: ${balances.joinToString("; ") { "${it.account.name} ${it.balance}" }} (jami ${balances.sumOf { it.balance }})")

        val planned = db.plannedExpenseDao().observeAll().first().filter { it.paidDate == null && !it.dueDate.isAfter(today.plusDays(21)) }.sortedBy { it.dueDate }
        if (planned.isNotEmpty()) {
            appendLine("Kutilayotgan to'lov/tushumlar (21 kun ichida):")
            planned.take(10).forEach { appendLine("• ${it.dueDate}: ${it.title} ${if (it.isIncome) "+" else "-"}${it.amount}") }
        }
        val savings = db.savingsGoalDao().observeAll().first()
        if (savings.isNotEmpty()) appendLine("Jamg'armalar: ${savings.joinToString("; ") { "${it.name} ${it.currentAmount}/${it.targetAmount}${it.deadline?.let { d -> " ($d gacha)" }.orEmpty()}" }}")
        val debts = db.debtDao().observeAll().first().filter { it.status == DebtStatus.OCHIQ }
        if (debts.isNotEmpty()) {
            val mine = debts.filter { it.direction == DebtDirection.MEN_QARZDORMAN }.sumOf { it.amount }
            val theirs = debts.filter { it.direction == DebtDirection.MENGA_QARZDOR }.sumOf { it.amount }
            appendLine("Qarzlar: men qarzdorman $mine, menga qarzdor $theirs so'm")
        }
        val unnoted = db.smsImportDao().observeUnnoted().first().size
        if (unnoted > 0) appendLine("Izoh yozilmagan SMS to'lovlar: $unnoted ta")
    }

    private fun StringBuilder.screen(today: LocalDate) {
        val provider = UsageStatsProvider(context)
        if (!provider.hasUsageAccess()) return
        val usage = provider.timeline(today).totalMsByApp.filter { it.value >= 60_000L && it.key != context.packageName }
        if (usage.isEmpty()) return
        val pm = context.packageManager
        fun label(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrDefault(pkg)
        appendLine("\nEKRAN VAQTI BUGUN: jami ${usage.values.sum() / 60_000} daqiqa")
        usage.entries.sortedByDescending { it.value }.take(6).forEach { appendLine("• ${label(it.key)}: ${it.value / 60_000} daq") }
    }

    companion object {
        /** Older turns are dropped so a long chat doesn't grow the bill without bound. */
        private const val MAX_CHAT_TURNS = 16
        private const val MAX_CATEGORY_BATCH = 40
    }
}
