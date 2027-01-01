package app.chaiapp.feature.diary

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.core.tea.buildTeaProfile
import app.chaiapp.open

/** Чайный профиль: считается на телефоне без ИИ по записям дневника. */
@Composable
internal fun ProfileRoute(nav: NavHostController) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val brews by remember { app.repository.diary }.collectAsStateWithLifecycle(null)
    val shown = brews ?: return
    val language = app.answerLanguage()
    val profile = remember(shown, language) { buildTeaProfile(shown, language) }
    ProfileScreen(profile, language, onOpenTea = { nav.open("card/$it") })
}
