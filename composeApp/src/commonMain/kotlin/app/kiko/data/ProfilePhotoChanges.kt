package app.kiko.data

import kotlinx.coroutines.flow.MutableStateFlow

/** Compte les changements de photo, pour que les écrans déjà ouverts (Moi) relisent le profil. */
object ProfilePhotoChanges {
    val count = MutableStateFlow(0)

    fun bump() {
        count.value++
    }
}
