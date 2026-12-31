package app.kiko.data

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay

/** La démo : le parcours A2 d'indonésien des maquettes, en cours à l'étape 3. */
@Suppress("TooManyFunctions")
class DemoLearnService : LearnService {
    private val kamuAnda =
        NoteDetail(
            id = "n-kamu",
            language = "id",
            topic = NoteTopic.Culture,
            level = "A2",
            title = "Kamu, Anda ou Bapak : qui tutoyer ?",
            blocks =
                listOf(
                    NoteBlock.Paragraph(
                        "En Indonésie, on évite souvent de dire « tu ». " +
                            "Avec quelqu'un de plus âgé, on dit **Bapak** (Pak) ou **Ibu** (Bu).",
                    ),
                    NoteBlock.Examples(
                        listOf(
                            NoteExample("Kamu mau ke mana ?", "amis, même âge"),
                            NoteExample("Anda mau ke mana ?", "poli, un peu formel"),
                            NoteExample("Bapak mau ke mana ?", "un homme plus âgé"),
                        ),
                    ),
                    NoteBlock.Tip("Dans le doute, commence par **Kak** : c'est chaleureux et respectueux."),
                ),
            readMinutes = 6,
            author = "Ayu",
            authorCity = "Bandung",
            reviewers = 3,
            contributors = 4,
            versions = 4,
            lastEditor = "Budi",
            likes = 312,
            liked = false,
            canImprove = false,
            stepLevel = "A2",
            stepPosition = 3,
        )

    private val weekend =
        MissionDetail(
            id = "m-weekend",
            title = "Raconte ton week-end",
            description = "Dans une vraie conversation, à l'écrit ou en appel",
            level = "A2",
            expressions =
                listOf(
                    MissionExpression("Hari Sabtu saya…", "samedi, je…"),
                    MissionExpression("Seru banget !", "c'était génial !"),
                    MissionExpression("Kemarin hujan", "hier il pleuvait"),
                    MissionExpression("Akhirnya…", "finalement…"),
                ),
            stepLevel = "A2",
            stepPosition = 4,
            attempt = MissionAttempt("a1", "ayu", "Ayu", "c-ayu", setOf(0, 1), validated = false),
        )

    private val start = Clock.System.now()

    @Suppress("LongParameterList") // les colonnes d'un mot
    private fun word(
        id: String,
        term: String,
        meaning: String?,
        example: String?,
        from: String,
        box: Int = 0,
        addedDaysAgo: Int = 0,
        source: WordSource = WordSource.Chat,
    ) = NotebookEntry(
        id,
        "id",
        term,
        meaning,
        example,
        from,
        due = box == 0,
        box = box,
        addedAt = start - addedDaysAgo.days,
        dueAt = if (box == 0) start else start + (1 shl box).days,
        source = source,
    )

    private val words =
        mutableListOf(
            word("w1", "seru banget", "c'était génial", "Konsernya seru banget!", "Ayu"),
            word("w2", "kemarin", "hier", "Kemarin hujan deras.", "Budi", addedDaysAgo = 1),
            word("w3", "akhirnya", "finalement", "Akhirnya saya sampai di rumah.", "Ayu", box = 1, addedDaysAgo = 2),
            word("w4", "pasar", "marché", "Ibu pergi ke pasar pagi-pagi.", "Ayu", box = 3, addedDaysAgo = 20),
            word("w5", "enak", "bon, délicieux", "Nasi gorengnya enak sekali.", "Budi", box = 4, addedDaysAgo = 31),
            word("w7", "sebentar lagi", null, null, "Budi", addedDaysAgo = 3, source = WordSource.Call),
            word(
                "w8",
                "Saya sangat suka film itu.",
                "« Sangat » se place avant ce qu'il renforce.",
                "Saya suka film itu sangat.",
                "Ayu",
                box = 1,
                addedDaysAgo = 4,
                source = WordSource.Correction,
            ),
            word("w6", "pedas", "épicé", "Sambal ini terlalu pedas.", "Nadia", box = 2, addedDaysAgo = 9),
        )

    @Suppress("LongMethod") // une note de démo par bloc
    override suspend fun notes(): List<NoteSummary> {
        delay(200)
        return listOf(
            NoteSummary(
                "n-kamu",
                "id",
                NoteTopic.Culture,
                "A2",
                kamuAnda.title,
                "En Indonésie, on évite souvent de dire « tu ».",
                6,
                "Ayu",
                3,
                4,
                312,
                false,
            ),
            NoteSummary(
                "n-sudah",
                "id",
                NoteTopic.Grammar,
                "A2",
                "Sudah, belum, sedang : le temps sans conjugaison",
                "Puisque le verbe ne change pas, ce sont de petits mots qui placent l'action dans le temps.",
                4,
                "Ziko",
                0,
                0,
                128,
                true,
            ),
            NoteSummary(
                "n-kemarin",
                "id",
                NoteTopic.Grammar,
                "A2",
                "Le passé d'un coup d'œil : kemarin, tadi, dulu",
                "Pour parler du passé, il suffit souvent d'un mot de temps.",
                4,
                "Budi",
                3,
                0,
                96,
                false,
            ),
            NoteSummary(
                "n-sons",
                "id",
                NoteTopic.Pronunciation,
                "A1",
                "Lire l'indonésien à voix haute",
                "Presque tout se prononce comme c'est écrit. Quelques lettres font exception : c, g, r et ng.",
                3,
                "Ayu",
                2,
                0,
                204,
                true,
            ),
            NoteSummary(
                "n-dong",
                "id",
                NoteTopic.Expressions,
                "B1",
                "Dong, deh, sih, kok : les petits mots de l'oral",
                "Ils ne changent pas le sens de la phrase, mais ils disent ton humeur.",
                5,
                "Budi",
                2,
                1,
                173,
                false,
            ),
        )
    }

    override suspend fun note(id: String): NoteDetail = kamuAnda.copy(id = id)

    /** Les notes finies pendant la démo : leur étape avance, comme sur le serveur. */
    private val finishedAt = mutableMapOf<String, Instant>()

    override suspend fun markRead(noteId: String) = Unit

    override suspend fun finishNote(noteId: String) {
        finishedAt[noteId] = Clock.System.now()
    }

    override suspend fun likeNote(
        noteId: String,
        liked: Boolean,
    ): Int = if (liked) 313 else 312

    override suspend fun proposeChange(
        noteId: String,
        blocks: List<NoteBlock>,
        changes: List<NoteChange>,
        explanation: String?,
    ) {
        delay(400)
    }

    override suspend fun proposalsToReview(): List<NoteProposal> = emptyList()

    override suspend fun vote(
        proposalId: String,
        approve: Boolean,
    ): String = "pending"

    @Suppress("LongMethod") // le parcours de démo, étape par étape
    override suspend fun path(
        language: String?,
        level: String?,
    ): PathView {
        delay(200)
        val lvl = level ?: "A2"
        val steps =
            if (lvl != "A2") {
                emptyList()
            } else {
                listOf(
                    PathStep("s1", 1, StepKind.Note, "n-sudah", null, "Sudah, belum, sedang", 4, StepStatus.Done, null),
                    PathStep(
                        "s2",
                        2,
                        StepKind.Mission,
                        null,
                        "m-famille",
                        "Présente ta famille",
                        10,
                        StepStatus.Done,
                        "Ayu",
                    ),
                    PathStep(
                        "s3",
                        3,
                        StepKind.Note,
                        "n-kamu",
                        null,
                        "Kamu, Anda ou Bapak",
                        6,
                        StepStatus.Started,
                        null,
                    ),
                    PathStep(
                        "s4",
                        4,
                        StepKind.Mission,
                        null,
                        "m-weekend",
                        "Raconte ton week-end",
                        10,
                        StepStatus.Todo,
                        null,
                    ),
                    PathStep(
                        "s5",
                        5,
                        StepKind.Note,
                        "n-kemarin",
                        null,
                        "Le passé d'un coup d'œil",
                        4,
                        StepStatus.Todo,
                        null,
                    ),
                    PathStep("s6", 6, StepKind.CallTest, null, null, null, 10, StepStatus.Todo, null),
                ).map { step ->
                    finishedAt[step.noteId]?.let { step.copy(status = StepStatus.Done, updatedAt = it) } ?: step
                }
            }
        return PathView(
            "id",
            lvl,
            "A2",
            "B1",
            steps.count { it.status == StepStatus.Done },
            steps.size,
            steps,
            listOf("A1", "A2", "B1", "B2", "C1"),
        )
    }

    override suspend fun mission(id: String): MissionDetail = weekend.copy(id = id)

    override suspend fun startMission(
        missionId: String,
        partnerId: String,
    ) = Unit

    override suspend fun partnerMissions(conversationId: String): List<PartnerMission> = emptyList()

    override suspend fun validateMission(attemptId: String) = Unit

    override suspend fun validateLevel(
        learnerId: String,
        language: String,
    ): String = "B1"

    override suspend fun notebook(dueOnly: Boolean): List<NotebookEntry> = words.filter { !dueOnly || it.due }

    override suspend fun addWord(
        term: String,
        language: String,
        meaning: String?,
        example: String?,
        source: WordSource,
        sourceName: String?,
    ) {
        // Comme sur le serveur : un mot déjà noté garde sa marche, on complète seulement son sens et son exemple.
        val known = words.indexOfFirst { it.language == language && it.term.equals(term.trim(), ignoreCase = true) }
        if (known >= 0) {
            val entry = words[known]
            words[known] = entry.copy(meaning = meaning ?: entry.meaning, example = example ?: entry.example)
        } else {
            val now = Clock.System.now()
            val id = "n${words.size}-${now.toEpochMilliseconds()}"
            words.add(
                0,
                NotebookEntry(
                    id,
                    language,
                    term.trim(),
                    meaning,
                    example,
                    sourceName,
                    due = true,
                    addedAt = now,
                    dueAt = now,
                    source = source,
                ),
            )
        }
    }

    override suspend fun reviewWord(
        id: String,
        known: Boolean,
    ) {
        val i = words.indexOfFirst { it.id == id }
        if (i < 0) return
        val box = if (known) (words[i].box + 1).coerceAtMost(5) else 0
        // Raté, il reste à revoir : dans la démo, on n'attend pas les dix minutes.
        val dueAt = Clock.System.now() + if (known) (1 shl box).days else 10.minutes
        words[i] = words[i].copy(due = !known, box = box, dueAt = dueAt)
    }

    override suspend fun deleteWord(id: String) {
        words.removeAll { it.id == id }
    }

    private var kept =
        listOf(
            KeptReview(
                "k1",
                "Jangan lupa bawa payung, nanti sore hujan!",
                "Ayu",
                language = "id",
                due = true,
                conversationId = "c-ayu",
            ),
            KeptReview(
                "k2",
                "Semoga harimu menyenangkan 🌿",
                "Budi",
                language = "id",
                due = true,
                conversationId = "c-budi",
            ),
        )

    override suspend fun keptReviews(): List<KeptReview> = kept

    override suspend fun reviewKept(
        messageId: String,
        known: Boolean,
    ) {
        kept = kept.map { if (it.id == messageId) it.copy(due = !known) else it }
    }

    override suspend fun myCorrections(): List<ReceivedCorrection> =
        listOf(
            ReceivedCorrection(
                "m:demo1",
                "Saya suka film itu sangat.",
                "Saya sangat suka film itu.",
                "« Sangat » se place avant ce qu'il renforce.",
                "Ayu",
                "id",
            ),
            ReceivedCorrection(
                "m:demo2",
                "Saya sudah tinggal di Lyon sejak lima tahun.",
                "Saya sudah tinggal di Lyon selama lima tahun.",
                "« Sejak » + une date, « selama » + une durée.",
                "Nadia",
                "id",
            ),
            ReceivedCorrection(
                "p:demo3",
                "Aku suka sekali makan pedas",
                "Aku suka sekali makanan pedas",
                null,
                "Budi",
                "id",
            ),
        )
}
