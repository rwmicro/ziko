package app.kiko.data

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

    private val words =
        mutableListOf(
            NotebookEntry("w1", "id", "seru banget", "c'était génial", "Konsernya seru banget!", "Ayu", due = true),
            NotebookEntry("w2", "id", "kemarin", "hier", "Kemarin hujan deras.", "Budi", due = true),
            NotebookEntry(
                "w3",
                "id",
                "akhirnya",
                "finalement",
                "Akhirnya saya sampai di rumah.",
                "Ayu",
                due = false,
                box = 1,
            ),
            NotebookEntry(
                "w4",
                "id",
                "pasar",
                "marché",
                "Ibu pergi ke pasar pagi-pagi.",
                "Ayu",
                due = false,
                box = 3,
            ),
            NotebookEntry(
                "w5",
                "id",
                "enak",
                "bon, délicieux",
                "Nasi gorengnya enak sekali.",
                "Budi",
                due = false,
                box = 4,
            ),
            NotebookEntry(
                "w6",
                "id",
                "pedas",
                "épicé",
                "Sambal ini terlalu pedas.",
                "Nadia",
                due = false,
                box = 2,
            ),
        )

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
                2,
                1,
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
        )
    }

    override suspend fun note(id: String): NoteDetail = kamuAnda.copy(id = id)

    override suspend fun markRead(noteId: String) = Unit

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
                )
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
        if (words.none { it.term.equals(term, ignoreCase = true) }) {
            words.add(0, NotebookEntry("w${words.size + 1}", language, term, meaning, example, sourceName, due = true))
        }
    }

    override suspend fun reviewWord(
        id: String,
        known: Boolean,
    ) {
        val i = words.indexOfFirst { it.id == id }
        if (i >= 0) words[i] = words[i].copy(due = !known, box = if (known) words[i].box + 1 else 0)
    }

    override suspend fun deleteWord(id: String) {
        words.removeAll { it.id == id }
    }

    private var kept =
        listOf(
            KeptReview("k1", "Jangan lupa bawa payung, nanti sore hujan!", "Ayu", language = "id", due = true),
            KeptReview("k2", "Semoga harimu menyenangkan 🌿", "Budi", language = "id", due = true),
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
