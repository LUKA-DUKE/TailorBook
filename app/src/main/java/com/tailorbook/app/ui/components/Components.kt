package com.tailorbook.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tailorbook.app.R
import com.tailorbook.app.data.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Small in-memory thumbnail cache (about 4 MB) so scrolling lists stays smooth. */
private object ThumbCache : LruCache<String, Bitmap>(4 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

@Composable
fun LocalPhoto(
    images: ImageStore,
    name: String?,
    size: Dp,
    fallbackText: String,
    modifier: Modifier = Modifier,
    circle: Boolean = true,
) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bmp by produceState<Bitmap?>(initialValue = name?.let { ThumbCache.get("$it@$px") }, name, px) {
        if (name == null) { value = null; return@produceState }
        val key = "$name@$px"
        value = ThumbCache.get(key) ?: withContext(Dispatchers.IO) { images.thumbnail(name, px) }?.also { ThumbCache.put(key, it) }
    }
    val shape = if (circle) CircleShape else RoundedCornerShape(12.dp)
    Box(
        modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            val initials = fallbackText.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
            Text(initials, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold,
                style = if (size > 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
        }
    }
}

/** Camera / gallery picker. Uses system intents, so no CAMERA or storage permission is needed. */
@Composable
fun PhotoPickerRow(
    images: ImageStore,
    label: String,
    photo: String?,
    onPhoto: (String?) -> Unit,
    fallbackText: String = label,
) {
    val scope = rememberCoroutineScope()
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun importUri(uri: Uri) {
        busy = true
        scope.launch {
            val name = images.import(uri)
            busy = false
            if (name != null) onPhoto(name)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let(::importUri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(::importUri)
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        LocalPhoto(images, photo, 64.dp, fallbackText, circle = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            if (busy) Text(stringResource(R.string.saving_photo), style = MaterialTheme.typography.bodySmall)
            Row {
                IconButton(onClick = {
                    val uri = images.newCameraUri(); cameraUri = uri; camera.launch(uri)
                }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.CameraAlt, contentDescription = stringResource(R.string.take_photo))
                }
                IconButton(onClick = {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = stringResource(R.string.choose_photo))
                }
                if (photo != null) {
                    IconButton(onClick = { onPhoto(null) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove_photo))
                    }
                }
            }
        }
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    warning: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    imeAction: ImeAction = ImeAction.Next,
    singleLine: Boolean = true,
    suffix: String? = null,
    prefix: String? = null,
    onDone: (() -> Unit)? = null,
    readOnly: Boolean = false,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        isError = error != null,
        supportingText = when {
            error != null -> { { Text(error, color = MaterialTheme.colorScheme.error) } }
            warning != null -> { { Text(warning, color = Color(0xFFB26A00)) } }
            else -> null
        },
        singleLine = singleLine,
        minLines = minLines,
        readOnly = readOnly,
        suffix = suffix?.let { { Text(it) } },
        prefix = prefix?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, capitalization = capitalization, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                action?.invoke()
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = valueColor)
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun BigOutlinedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** "Saved ✓" chip shown briefly after each save. */
@Composable
fun SavedChip(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(50)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.saved), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = stringResource(R.string.cancel),
    onDismissButton: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismissButton ?: onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(dismiss) } },
    )
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(50), modifier = modifier) {
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Opens the system date picker dialog (no network, works on Android 8+). */
fun showDatePicker(context: android.content.Context, initialEpochDay: Long, minEpochDay: Long?, onPicked: (Long) -> Unit) {
    val d = java.time.LocalDate.ofEpochDay(initialEpochDay)
    val dlg = android.app.DatePickerDialog(context, { _, y, m, day ->
        onPicked(java.time.LocalDate.of(y, m + 1, day).toEpochDay())
    }, d.year, d.monthValue - 1, d.dayOfMonth)
    minEpochDay?.let {
        dlg.datePicker.minDate = java.time.LocalDate.ofEpochDay(it).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    dlg.show()
}

@Composable
fun ClickableField(label: String, value: String, onClick: () -> Unit, error: String? = null) {
    Box {
        AppTextField(value = value, onValueChange = {}, label = label, readOnly = true, error = error)
        // Transparent overlay so a tap anywhere on the field opens the picker.
        Box(Modifier.matchParentSize().clickable(onClick = onClick))
    }
}

/** Small "BETA" badge shown next to the app name. */
@Composable
fun BetaBadge(modifier: Modifier = Modifier, onDark: Boolean = false) {
    val bg = if (onDark) Color(0xFFF2A541) else MaterialTheme.colorScheme.tertiaryContainer
    val fg = if (onDark) Color(0xFF412D00) else MaterialTheme.colorScheme.onTertiaryContainer
    Surface(color = bg, shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(stringResource(R.string.beta), color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** "Designed by OJOGBE COMMS SERVICES" credit line. */
@Composable
fun DesignerCredit(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.designed_by_label), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.designer_name), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.version_beta, com.tailorbook.app.BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
