package com.music.bitchord.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.normalizeProfileUsername
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.thumbnailBorder
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Copies user-picked profile avatars into app-private storage so they stay
 * available offline across reboots and force-stops.
 */
object ProfilePhotoStore {
    private const val DIR_NAME = "profile_photos"
    private const val MAX_DIM_PX = 768

    fun saveFromUri(context: Context, sourceUri: Uri): String? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while (bounds.outWidth / sample > MAX_DIM_PX * 2 || bounds.outHeight / sample > MAX_DIM_PX * 2) {
            sample *= 2
        }
        val decoded = resolver.openInputStream(sourceUri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching null

        val maxSide = maxOf(decoded.width, decoded.height)
        val scaled = if (maxSide > MAX_DIM_PX) {
            val factor = MAX_DIM_PX.toFloat() / maxSide.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * factor).toInt().coerceAtLeast(1),
                (decoded.height * factor).toInt().coerceAtLeast(1),
                true,
            ).also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }

        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val dest = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(dest).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        scaled.recycle()
        Uri.fromFile(dest).toString()
    }.getOrElse {
        DebugLog.w("BitChord", "Failed to save profile photo: ${it.message}")
        null
    }

    fun deletePhotoFile(uriString: String?) {
        val uri = uriString?.takeIf { it.startsWith("file://") } ?: return
        runCatching {
            val path = Uri.parse(uri).path ?: return@runCatching
            val file = File(path)
            if (file.parentFile?.name == DIR_NAME && file.exists()) {
                file.delete()
            }
        }
    }
}

/**
 * Compact Apple-ID-style local profile card placed at the head of Settings so
 * users always see their identity and can tap straight into editing it.
 */
@Composable
fun ProfileIdBannerCard(
    displayName: String,
    username: String,
    photoUri: String?,
    localId: String,
    joinDate: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shownName = displayName.ifBlank { stringResource(R.string.local_profile_default_name) }
    val handle = username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: localId

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        LocalProfileAvatar(
            photoUri = photoUri,
            displayName = displayName,
            size = 56.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shownName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W700),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$handle · $joinDate",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.profile_card_tap_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Full local Profile / ID Card screen: frosted card preview, gallery avatar
 * picker, editable display name & username, and basic offline metadata.
 */
@Composable
fun LocalProfileScreen(
    localSongCount: Int,
    localPlaylistCount: Int,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedName by AppSettings.profileDisplayName.collectAsStateWithLifecycle()
    val savedUsername by AppSettings.profileUsername.collectAsStateWithLifecycle()
    val photoUri by AppSettings.profilePhotoUri.collectAsStateWithLifecycle()
    val localId by AppSettings.profileLocalId.collectAsStateWithLifecycle()
    val joinDate by AppSettings.profileJoinDate.collectAsStateWithLifecycle()

    var nameInput by rememberSaveable(savedName) { mutableStateOf(savedName) }
    var usernameInput by rememberSaveable(savedUsername) { mutableStateOf(savedUsername) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val previous = photoUri
            val saved = withContext(Dispatchers.IO) {
                ProfilePhotoStore.saveFromUri(context, uri)
            }
            if (saved != null) {
                AppSettings.setProfilePhotoUri(saved)
                if (previous != null && previous != saved) {
                    ProfilePhotoStore.deletePhotoFile(previous)
                }
                Toast.makeText(context, context.getString(R.string.profile_photo_updated), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, context.getString(R.string.profile_photo_save_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val shownName = nameInput.trim().ifBlank { stringResource(R.string.local_profile_default_name) }
    val normalizedHandle = normalizeProfileUsername(usernameInput)
    val shownHandle = normalizedHandle.takeIf { it.isNotEmpty() }?.let { "@$it" } ?: "@listener"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = PAGE_GUTTER),
    ) {
        Text(
            text = stringResource(R.string.profile_title),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )

        // Frosted ID Card preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ),
                )
                .border(0.75.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clickable { photoPicker.launch("image/*") },
                    ) {
                        LocalProfileAvatar(
                            photoUri = photoUri,
                            displayName = nameInput,
                            size = 76.dp,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.profile_change_photo),
                                tint = onAccent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shownName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.W700),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = shownHandle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = localId,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.1.sp,
                            ),
                            color = accent,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(accent)
                            .clickable { photoPicker.launch("image/*") }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.profile_change_photo),
                            style = MaterialTheme.typography.labelLarge,
                            color = onAccent,
                        )
                    }
                    if (!photoUri.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    val prev = photoUri
                                    AppSettings.setProfilePhotoUri(null)
                                    ProfilePhotoStore.deletePhotoFile(prev)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.profile_photo_removed),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.profile_remove_photo),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.profile_identity_header).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(16.dp),
        ) {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { if (it.length <= 40) nameInput = it },
                label = { Text(stringResource(R.string.profile_display_name)) },
                placeholder = { Text(stringResource(R.string.local_profile_default_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = usernameInput,
                onValueChange = { if (it.length <= 25) usernameInput = it },
                label = { Text(stringResource(R.string.profile_username)) },
                placeholder = { Text("listener") },
                prefix = { Text("@") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val isDirty = nameInput.trim() != savedName || normalizedHandle != savedUsername
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isDirty) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    .clickable(enabled = isDirty) {
                        val cleanName = nameInput.trim()
                        AppSettings.setProfileIdentity(cleanName, normalizedHandle)
                        if (cleanName.isNotBlank()) {
                            ListenTogether.setNickname(cleanName)
                        }
                        Toast.makeText(context, context.getString(R.string.profile_saved), Toast.LENGTH_SHORT).show()
                    }
                    .padding(vertical = 13.dp),
            ) {
                Text(
                    text = stringResource(R.string.profile_save),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.W700),
                    color = if (isDirty) onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.profile_details_header).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        ) {
            ProfileMetaRow(Icons.Rounded.Badge, stringResource(R.string.profile_local_id), localId)
            ProfileMetaDivider()
            ProfileMetaRow(Icons.Rounded.CalendarMonth, stringResource(R.string.profile_joined), joinDate)
            ProfileMetaDivider()
            ProfileMetaRow(Icons.Rounded.LibraryMusic, stringResource(R.string.songs), localSongCount.toString())
            ProfileMetaDivider()
            ProfileMetaRow(Icons.Rounded.QueueMusic, stringResource(R.string.playlists), localPlaylistCount.toString())
            ProfileMetaDivider()
            ProfileMetaRow(Icons.Rounded.OfflinePin, stringResource(R.string.profile_mode_label), stringResource(R.string.profile_mode_offline))
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun LocalProfileAvatar(
    photoUri: String?,
    displayName: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (!photoUri.isNullOrBlank()) {
        AsyncImage(
            model = photoUri,
            contentDescription = stringResource(R.string.profile_title),
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .thumbnailBorder(CircleShape),
        )
    } else {
        val initials = displayName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
        ) {
            if (initials.isNotEmpty()) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.W700,
                        fontSize = (size.value * 0.38f).sp,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = stringResource(R.string.profile_title),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(size * 0.56f),
                )
            }
        }
    }
}

@Composable
private fun ProfileMetaRow(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileMetaDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 48.dp)
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    )
}
