package app.chaiapp.core.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.colors
import java.io.File

/* Страница с фото: оно стоит на месте и гаснет, когда листы наезжают на него. Так устроены карточка чая и форма. */

/** Фото или, пока ИИ рисует ([painting]), слонёнок с красками. */
@Composable
fun PhotoBehind(type: TeaType?, own: File?, scroll: ScrollState, painting: Boolean = false) {
    val low = isLowWindow()
    val height = if (low) ChaiSize.photoHeroLow else ChaiSize.photoHero
    val frame = Modifier
        .fillMaxWidth()
        .height(height)
        .graphicsLayer { alpha = (1f - scroll.value / (if (low) ChaiSize.overPhotoLow else ChaiSize.overPhoto).toPx()).coerceIn(0f, 1f) }
    if (painting) {
        // Низ закрыт листами, верх строкой состояния телефона
        val status = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        PaintingElephant(PaddingValues(top = status + ChaiSpace.s2, bottom = height - if (low) ChaiSize.overPhotoLow else ChaiSize.overPhoto), frame, stringResource(R.string.drawing))
    } else {
        TeaPhoto(type, own, HERO_PX, frame.melt(MeltSide.Bottom, height * 0.38f), alignment = if (isWideWindow()) WideAlignment else ShelfAlignment)
    }
}

/** Когда листы доехали до верха, часы телефона не должны спорить с текстом под ними. */
@Composable
fun StatusShade(type: TeaType?, scroll: ScrollState, onPhoto: Boolean = true) {
    if (!onPhoto) return
    val edge = with(LocalDensity.current) { ChaiSize.overPhotoFormLow.toPx() }
    val covered by remember(edge) { derivedStateOf { scroll.value > edge } }
    if (covered) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(type?.colors?.tint ?: ChaiColors.ground))
}
