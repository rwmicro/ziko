package app.kiko.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Range une photo en passant par la fonction « photo-upload », qui la contrôle et la nettoie.
 * Le stockage refuse une photo déposée directement. Rejouer le même envoi est sans effet.
 */
internal suspend fun SupabaseClient.uploadPhoto(bucket: String, path: String, bytes: ByteArray) {
    try {
        functions.invoke("photo-upload") {
            parameter("bucket", bucket)
            parameter("path", path)
            // Le délai ordinaire (10 s) est trop court pour une photo sur un réseau lent.
            timeout { requestTimeoutMillis = UPLOAD_MS }
            contentType(ContentType.Image.JPEG)
            setBody(bytes)
        }
    } catch (e: RestException) {
        throw AccountException(friendlyMessage(e), e)
    }
}

private const val UPLOAD_MS = 120_000L
