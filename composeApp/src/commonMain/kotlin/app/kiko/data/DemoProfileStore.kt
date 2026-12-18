package app.kiko.data

/**
 * État du profil modifiable partagé entre les services de démo :
 * « Modifier le profil » enregistre ici, et l'onglet « Moi » ainsi que « Voir mon profil »
 * relisent immédiatement les langues natales, les langues apprises et leurs niveaux, le prénom,
 * la ville et les intérêts.
 */
internal object DemoProfileStore {
    var profile: EditableProfile =
        EditableProfile(
            firstName = "Martin",
            city = "Lyon",
            showCity = true,
            interests = listOf("Cinéma", "Cuisine", "Voyage"),
            nativeLanguages = setOf("fr"),
            learning = "id",
            level = "A2",
            learningLanguages = listOf(LearningLanguage("id", "A2")),
        )
}
