package app.kiko.learn

import app.kiko.data.NoteDetail

/** Où mène une note. */
internal class NoteActions(
    val onBack: () -> Unit,
    val onImprove: (NoteDetail) -> Unit,
    val onOpenPath: (language: String, level: String) -> Unit,
    val onNext: (noteId: String) -> Unit,
    val onPractice: (conversationId: String, phrase: String) -> Unit,
    val onFindPartners: () -> Unit,
)
