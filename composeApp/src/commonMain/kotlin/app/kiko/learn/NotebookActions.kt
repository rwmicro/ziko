package app.kiko.learn

import app.kiko.data.PathStep

/** Ce que le Carnet peut ouvrir. */
@Suppress("LongParameterList") // un rappel par destination
internal class NotebookActions(
    /** La révision du jour, d'une traite : [ReviewScreen]. */
    val onReview: () -> Unit,
    /** Une page de [NotebookScreen] ; [WordStage] : la marche montrée d'abord dans « Tes mots ». */
    val onPage: (NotebookPage, WordStage?) -> Unit,
    val onSaved: () -> Unit,
    val onPath: (language: String) -> Unit,
    /** L'étape en cours d'un parcours : sa note, sa mission, ou le parcours pour l'appel test. */
    val onStep: (PathStep, language: String) -> Unit,
    val onOpenConversation: (String) -> Unit,
    val onFindPartners: () -> Unit,
    /** Un mot vient d'être noté. */
    val onNoted: () -> Unit,
)
