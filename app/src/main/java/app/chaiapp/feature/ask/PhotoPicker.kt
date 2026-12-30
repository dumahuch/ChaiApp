package app.chaiapp.feature.ask

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.chaiapp.R
import app.chaiapp.core.ui.LocalSnack
import kotlinx.coroutines.launch

/** Камера и галерея для одного экрана. */
internal class Pictures(val camera: (android.net.Uri) -> Unit, val gallery: () -> Unit)

@Composable
internal fun rememberPictures(onPicture: (android.net.Uri) -> Unit): Pictures {
    val snack = LocalSnack.current
    val noCamera = stringResource(R.string.camera_missing)
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> target?.takeIf { taken }?.let { onPicture(it.toUri()) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPicture) }
    return Pictures(
        camera = { uri ->
            target = uri.toString()
            try {
                camera.launch(uri)
            } catch (_: ActivityNotFoundException) {
                snack.show(noCamera)
            }
        },
        gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}

/** Открыть страницу в браузере. Только https: другого в карточке быть не может. */
internal fun Context.openPage(link: String): Boolean = try {
    if (!link.startsWith("https://")) false else {
        startActivity(Intent(Intent.ACTION_VIEW, link.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    }
} catch (_: ActivityNotFoundException) {
    false
}
