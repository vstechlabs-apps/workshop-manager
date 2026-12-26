package com.vstechlabs.crewroof.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.data.Pictures

/**
 * Asks "camera or phone?" and gives back what was taken or picked. The phone's own camera app takes the photo, so no camera permission is
 * needed; it stays only in this app.
 */
@Composable
fun rememberPhotoPick(most: Int, onPicked: (List<Uri>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    /** Kept, as Android may close the app while the camera is open. */
    var shot by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { ok -> shot?.let { if (ok) onPicked(listOf(it)) }; shot = null }
    val one = rememberLauncherForActivityResult(PickVisualMedia()) { if (it != null) onPicked(listOf(it)) }
    val several = rememberLauncherForActivityResult(PickMultipleVisualMedia(most.coerceAtLeast(2))) { if (it.isNotEmpty()) onPicked(it) }
    val images = PickVisualMediaRequest(PickVisualMedia.ImageOnly)

    if (ask) AlertDialog(
        { ask = false }, title = { Text(stringResource(R.string.add_photos)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.take_photo), Modifier.fillMaxWidth()) {
                    ask = false; val to = Pictures.shot(ctx); shot = to
                    try { camera.launch(to) } catch (_: ActivityNotFoundException) { Toast.makeText(ctx, R.string.no_camera, Toast.LENGTH_LONG).show() }
                }
                SoftButton(stringResource(R.string.from_phone), Modifier.fillMaxWidth()) { ask = false; if (most > 1) several.launch(images) else one.launch(images) }
            }
        },
        confirmButton = { TextButton({ ask = false }) { Text(stringResource(R.string.cancel)) } },
    )
    return { ask = true }
}
