package app.kiko.data

/**
 * Les photos posées dans la démo (« Modifier le profil »), partagées par les services de démo :
 * le profil les enregistre, la fiche publique les montre, le fil les « télécharge ».
 */
internal object DemoPhotos {
    const val AVATAR_PATH = "demo/me-avatar.jpg"
    const val COVER_PATH = "demo/me-cover.jpg"

    var avatar: ByteArray? = null
    var cover: ByteArray? = null

    val avatarPath: String? get() = avatar?.let { AVATAR_PATH }
    val coverPath: String? get() = cover?.let { COVER_PATH }

    fun set(kind: ProfilePhotoKind, bytes: ByteArray?) {
        if (kind == ProfilePhotoKind.Avatar) avatar = bytes else cover = bytes
    }

    fun bytes(path: String): ByteArray? =
        when (path) {
            AVATAR_PATH -> avatar
            COVER_PATH -> cover
            else -> null
        }
}
