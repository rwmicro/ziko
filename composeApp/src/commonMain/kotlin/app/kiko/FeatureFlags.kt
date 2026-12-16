package app.kiko

/** Interrupteurs de l'app, réglés à la compilation. */
object FeatureFlags {
    /**
     * Ziko Plus. À `false`, l'app tourne sans aucune trace de Plus : pas de carte ni de liens dans Moi,
     * pas d'écran d'abonnement, pas de fenêtre « limite de saluts », pas de bouton « ouvrir un salon ».
     */
    const val PLUS_ENABLED: Boolean = true
}
