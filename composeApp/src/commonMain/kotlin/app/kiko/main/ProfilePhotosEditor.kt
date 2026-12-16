package app.kiko.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.data.ProfilePhotoChanges
import app.kiko.data.ProfilePhotoKind
import app.kiko.data.ProfileService
import app.kiko.i18n.UiText
import app.kiko.chats.MediaFile
import app.kiko.media.prepareImage
import app.kiko.resources.Res
import app.kiko.resources.edit_photo_avatar
import app.kiko.resources.edit_photo_cover
import app.kiko.resources.edit_photo_cover_hint
import app.kiko.resources.edit_photo_remove_avatar
import app.kiko.resources.edit_photo_remove_cover
import app.kiko.resources.photo_invalid
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.guarded
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/**
 * Couverture et photo de profil, comme sur la fiche : la bannière en haut, la photo ronde
 * qui déborde dessous. Toucher l'une ou l'autre ouvre la galerie ; la photo part tout de suite.
 */
@Composable
internal fun ProfilePhotosEditor(
    profile: ProfileService,
    firstName: String,
    onError: (UiText) -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var avatarPath by remember { mutableStateOf<String?>(null) }
    var coverPath by remember { mutableStateOf<String?>(null) }
    // Aperçu immédiat de la photo choisie, avant même la fin de l'envoi.
    var avatarPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var coverPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf<ProfilePhotoKind?>(null) }
    LaunchedEffect(profile) {
        guarded(onError) { profile.stats() }?.let {
            avatarPath = it.avatarPath
            coverPath = it.coverPath
        }
    }

    fun save(kind: ProfilePhotoKind, photo: MediaFile?) {
        val preview = photo?.bytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
        busy = kind
        scope.launch {
            val done = guarded(onError) { profile.setProfilePhoto(kind, photo) }
            if (done != null) {
                if (kind == ProfilePhotoKind.Avatar) {
                    avatarPreview = preview
                    avatarPath = if (photo == null) null else avatarPath
                } else {
                    coverPreview = preview
                    coverPath = if (photo == null) null else coverPath
                }
                ProfilePhotoChanges.bump()
            }
            busy = null
        }
    }

    fun picker(kind: ProfilePhotoKind) =
        { file: io.github.vinceglb.filekit.PlatformFile? ->
            if (file != null) {
                scope.launch {
                    val prepared = prepareImage(file)
                    if (prepared == null) {
                        onError(UiText.Res(Res.string.photo_invalid, emptyList()))
                    } else {
                        save(kind, prepared)
                    }
                }
            }
        }
    val pickAvatar = rememberFilePickerLauncher(type = FileKitType.Image, onResult = picker(ProfilePhotoKind.Avatar))
    val pickCover = rememberFilePickerLauncher(type = FileKitType.Image, onResult = picker(ProfilePhotoKind.Cover))

    val cover = coverPreview ?: rememberPhoto(coverPath)
    val avatar = avatarPreview ?: rememberPhoto(avatarPath)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().padding(bottom = 44.dp)) {
            CoverBox(cover, busy, onPick = { pickCover.launch() })
            AvatarBox(firstName, avatar, busy, Modifier.align(Alignment.BottomStart), onPick = { pickAvatar.launch() })
        }
        Text(stringResource(Res.string.edit_photo_cover_hint), style = Kiko.type.caption, color = c.mid)
        RemoveLinks(avatar != null, cover != null, enabled = busy == null) { save(it, null) }
    }
}

/** « Retirer la photo » et « Retirer la couverture », seulement pour ce qui est posé. */
@Composable
private fun RemoveLinks(
    hasAvatar: Boolean,
    hasCover: Boolean,
    enabled: Boolean,
    onRemove: (ProfilePhotoKind) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (hasAvatar) {
            RemoveLink(stringResource(Res.string.edit_photo_remove_avatar), enabled) {
                onRemove(ProfilePhotoKind.Avatar)
            }
        }
        if (hasCover) {
            RemoveLink(stringResource(Res.string.edit_photo_remove_cover), enabled) {
                onRemove(ProfilePhotoKind.Cover)
            }
        }
    }
}

/** La bannière : la couverture choisie, ou l'invitation « Ajouter une couverture ». */
@Composable
private fun CoverBox(cover: ImageBitmap?, busy: ProfilePhotoKind?, onPick: () -> Unit) {
    val c = Kiko.colors
    val label = stringResource(Res.string.edit_photo_cover)
    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.primaryLight)
            .border(2.dp, c.hair, RoundedCornerShape(22.dp))
            .alpha(if (busy == ProfilePhotoKind.Cover) BUSY_ALPHA else 1f)
            .clickable(role = Role.Button, onClickLabel = label, enabled = busy == null, onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(cover, null, Modifier.fillMaxWidth().height(120.dp), contentScale = ContentScale.Crop)
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(KikoIcons.Photo, null, tint = c.primary, modifier = Modifier.size(22.dp))
                Text(label, style = Kiko.type.bodyStrong, color = c.primary)
            }
        }
        EditBadge(Modifier.align(Alignment.BottomEnd).padding(10.dp))
    }
}

/** La photo ronde qui déborde sous la bannière, comme sur la fiche. */
@Composable
private fun AvatarBox(
    firstName: String,
    avatar: ImageBitmap?,
    busy: ProfilePhotoKind?,
    modifier: Modifier,
    onPick: () -> Unit,
) {
    val label = stringResource(Res.string.edit_photo_avatar)
    Box(
        modifier
            .offset(x = 16.dp, y = 44.dp)
            .alpha(if (busy == ProfilePhotoKind.Avatar) BUSY_ALPHA else 1f)
            .clickable(role = Role.Button, onClickLabel = label, enabled = busy == null, onClick = onPick),
    ) {
        KikoAvatar(
            firstName.ifBlank { "?" },
            Modifier.border(4.dp, Kiko.colors.paper, CircleShape),
            size = 88.dp,
            image = avatarImage(avatar),
        )
        EditBadge(Modifier.align(Alignment.BottomEnd))
    }
}

private const val BUSY_ALPHA = 0.5f

/** Petit crayon blanc posé sur la photo : on comprend qu'on peut la changer. */
@Composable
private fun EditBadge(modifier: Modifier) {
    val c = Kiko.colors
    Box(
        modifier
            .size(30.dp)
            .background(c.surface, CircleShape)
            .border(2.dp, c.hair, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(KikoIcons.Pencil, null, tint = c.ink, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun RemoveLink(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = Kiko.type.captionStrong,
        color = Kiko.colors.error,
        modifier = Modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
    )
}
