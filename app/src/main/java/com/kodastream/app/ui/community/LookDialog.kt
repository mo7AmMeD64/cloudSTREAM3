package com.kodastream.app.ui.community

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kodastream.app.R
import com.kodastream.app.data.AppPrefs
import com.kodastream.app.data.Community
import com.kodastream.app.data.CommunityCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

private const val AVATAR_PX = 256

private fun statusText(status: String): Int = when (status) {
    "ok" -> R.string.look_saved
    "locked" -> R.string.look_locked
    "wrong_code" -> R.string.look_wrong_code
    "too_many" -> R.string.look_too_many
    "used_up" -> R.string.look_used_up
    "bad_image" -> R.string.look_bad_image
    "avatar_limit" -> R.string.look_avatar_limit
    else -> errorText(status)
}

/** A square, upright, small JPEG of the picture at [uri], or null if it cannot be read. */
private fun squareJpeg(context: Context, uri: Uri): ByteArray? = runCatching {
    val decoded: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / AVATAR_PX))
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / AVATAR_PX)
        }
        checkNotNull(
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) },
        )
    }
    val side = minOf(decoded.width, decoded.height)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    val small = Bitmap.createScaledBitmap(square, AVATAR_PX, AVATAR_PX, true)
    ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}.getOrNull()

/** Picture, frame and the coupon code. What is allowed is decided by the server. */
@Composable
internal fun LookDialog(name: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val look = CommunityCache.look
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var code by remember { mutableStateOf("") }
    val accountPicture = remember { AppPrefs.profileAvatar(context) }
    val username = look?.username ?: name
    var newName by remember(username) { mutableStateOf(username) }

    fun load() = CommunityCache.loadLook(context) { message = errorText(it) }
    LaunchedEffect(Unit) { load() }

    fun send(done: Int = R.string.look_saved, request: suspend () -> String) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            // Closing the window must not cut a request off half way.
            withContext(NonCancellable) {
                val status = request()
                busy = false
                message = if (status == "ok") done else statusText(status)
                if (status == "ok") code = ""
                load()
            }
        }
    }

    fun upload(uri: Uri) = send {
        val jpeg = withContext(Dispatchers.IO) { squareJpeg(context, uri) }
        if (jpeg == null) "bad_image" else Community.setAvatar(context, jpeg)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) upload(uri)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.padding(16.dp).widthIn(max = 520.dp).fillMaxWidth(),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.look_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.community_close))
                    }
                }
                FramedAvatar(Community.avatarUrl(look?.avatar), username, look?.frame, 180.dp)
                Text(username, style = MaterialTheme.typography.titleMedium)

                Box(Modifier.fillMaxWidth().height(4.dp)) {
                    if (busy || (look == null && message == null)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                message?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }

                if (look == null) {
                    if (message != null) {
                        TextButton(onClick = {
                            message = null
                            load()
                        }) { Text(stringResource(R.string.retry)) }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it.take(20) },
                            label = { Text(stringResource(R.string.look_name)) },
                            supportingText = { Text(stringResource(R.string.look_left, look.nameLeft)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { send { Community.setUsername(context, newName) ?: "ok" } },
                            enabled = !busy && look.nameLeft > 0 && newName.trim().length >= 3 &&
                                newName.trim() != username,
                        ) { Text(stringResource(R.string.look_save)) }
                    }

                    Button(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !busy && look.avatarLeft > 0,
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.look_pick))
                    }
                    if (accountPicture != null) {
                        TextButton(
                            onClick = { upload(Uri.fromFile(File(accountPicture))) },
                            enabled = !busy && look.avatarLeft > 0,
                        ) {
                            Text(stringResource(R.string.look_use_account))
                        }
                    }
                    if (look.avatar != null) {
                        TextButton(onClick = { send { Community.removeAvatar(context) } }, enabled = !busy) {
                            Text(stringResource(R.string.look_remove))
                        }
                    }

                    Text(
                        stringResource(R.string.look_left, look.avatarLeft),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (look.unlocked) {
                        Text(stringResource(R.string.look_unlocked), style = MaterialTheme.typography.labelLarge)
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = code,
                                onValueChange = { code = it.take(40) },
                                label = { Text(stringResource(R.string.look_code)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { send(R.string.look_unlocked) { Community.redeem(context, code) } },
                                enabled = !busy && code.isNotBlank(),
                            ) { Text(stringResource(R.string.look_redeem)) }
                        }
                    }

                    // The first cell takes the frame off.
                    (listOf<AvatarFrame?>(null) + AvatarFrameList).chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { frame ->
                                val locked = frame != null && !look.canUse(frame.id)
                                FrameCell(
                                    frame = frame,
                                    avatarUrl = Community.avatarUrl(look.avatar),
                                    userName = username,
                                    selected = look.frame == frame?.id,
                                    locked = locked,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (locked) {
                                            message = R.string.look_locked
                                        } else {
                                            send { Community.setFrame(context, frame?.id) }
                                        }
                                    },
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameCell(
    frame: AvatarFrame?,
    avatarUrl: String?,
    userName: String,
    selected: Boolean,
    locked: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(2.dp, border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FramedAvatar(avatarUrl, userName, frame?.id, 80.dp, locked = locked)
        Text(
            stringResource(frame?.name ?: R.string.look_no_frame),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
