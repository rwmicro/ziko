package app.kiko.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.LocalAppConfig
import app.kiko.chats.MediaFile
import app.kiko.media.prepareImage
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.common_photo
import app.kiko.resources.post_caption
import app.kiko.resources.post_kind_photo
import app.kiko.resources.post_kind_voice
import app.kiko.resources.post_text_placeholder
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.rememberDecodedBitmap
import app.kiko.ui.theme.Kiko
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** À partir de là, le compteur dit ce qu'il reste ; puis il passe en rouge. */
private const val COUNTDOWN_FROM = 200
private const val COUNTDOWN_ALERT = 50

/** La carte d'écriture : avatar, langue, texte, média, et la barre Photo/Vocal en bas. */
@Composable
internal fun NewPostCard(draft: NewPostDraft, authorName: String, language: String) {
    val scope = rememberCoroutineScope()
    val pickPhoto = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        if (file != null) scope.launch { draft.attach(prepareImage(file)) }
    }
    KikoCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AuthorRow(authorName, language)
                PostText(draft)
                draft.photo?.let { AttachedPhoto(it, onPick = { pickPhoto.launch() }, onRemove = draft::removePhoto) }
                if (draft.voice != null) AttachedVoice(draft)
                if (draft.recorderOpen && draft.voice == null) NewPostRecorder(draft)
            }
            HorizontalDivider(color = Kiko.colors.hair, thickness = 0.75.dp)
            AttachBar(draft, onPick = { pickPhoto.launch() })
        }
    }
}

@Composable
private fun AuthorRow(name: String, language: String) {
    val c = Kiko.colors
    val flag = countryFlag(if (language == "id") "ID" else language.uppercase())
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoAvatar(name.ifBlank { "Z" }, size = 36.dp)
        if (name.isNotBlank()) {
            Text(
                name,
                style = Kiko.type.bodyStrong,
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            "$flag ${Languages.byCode(language)?.displayName() ?: language.uppercase()}",
            style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
            color = c.mid,
            modifier = Modifier
                .clip(CircleShape)
                .background(c.tint)
                .padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun PostText(draft: NewPostDraft) {
    val c = Kiko.colors
    val style = Kiko.type.body.copy(fontSize = 16.5.sp, lineHeight = 23.sp)
    Box(Modifier.fillMaxWidth().heightIn(min = 112.dp)) {
        if (draft.body.isEmpty()) {
            Text(
                stringResource(if (draft.hasMedia) Res.string.post_caption else Res.string.post_text_placeholder),
                style = style,
                color = c.soft,
            )
        }
        BasicTextField(
            value = draft.body,
            onValueChange = draft::write,
            textStyle = style.copy(color = c.ink),
            cursorBrush = SolidColor(c.primary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
        )
    }
}

/** La photo jointe : la toucher en choisit une autre. */
@Composable
private fun AttachedPhoto(photo: MediaFile, onPick: () -> Unit, onRemove: () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
            .clip(shape)
            .background(c.tint)
            .border(0.75.dp, c.hair, shape)
            .clickable(role = Role.Button, onClick = onPick),
    ) {
        rememberDecodedBitmap(photo.bytes)?.let {
            Image(
                it,
                stringResource(Res.string.common_photo),
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(role = Role.Button, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun AttachedVoice(draft: NewPostDraft) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VoiceRow(
            seconds = draft.voiceSeconds,
            playing = draft.playing,
            onToggle = draft::togglePlaying,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(c.tint)
                .clickable(role = Role.Button, onClick = draft::clearVoice),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.Close, null, tint = c.mid, modifier = Modifier.size(16.dp))
        }
    }
}

/** Joindre une photo ou un vocal, et la place qu'il reste pour le texte. */
@Composable
private fun AttachBar(draft: NewPostDraft, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (LocalAppConfig.current.switches.photos) {
            AttachPill(
                icon = KikoIcons.Photo,
                label = stringResource(Res.string.post_kind_photo),
                active = draft.photo != null,
                onClick = onPick,
            )
        }
        AttachPill(
            icon = KikoIcons.Mic,
            label = stringResource(Res.string.post_kind_voice),
            active = draft.recorderOpen || draft.voice != null,
            onClick = draft::toggleRecorder,
        )
        Spacer(Modifier.weight(1f))
        if (draft.body.isNotEmpty()) LengthCount(draft.body.length)
    }
}

@Composable
private fun LengthCount(length: Int) {
    val c = Kiko.colors
    val remaining = MAX_BODY - length
    Text(
        if (remaining <= COUNTDOWN_FROM) "$remaining" else "$length/$MAX_BODY",
        style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
        color = when {
            remaining <= COUNTDOWN_ALERT -> c.error
            remaining <= COUNTDOWN_FROM -> c.primary
            else -> c.soft
        },
        modifier = Modifier.padding(end = 4.dp),
    )
}

@Composable
private fun AttachPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (active) c.primaryLight else c.tint)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = if (active) c.primary else c.mid, modifier = Modifier.size(16.dp))
        Text(
            label,
            style = Kiko.type.captionStrong,
            color = if (active) c.primaryDark else c.ink,
            maxLines = 1,
        )
    }
}
