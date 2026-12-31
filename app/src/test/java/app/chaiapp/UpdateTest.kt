package app.chaiapp

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.chaiapp.feature.update.ReleaseSource
import app.chaiapp.feature.update.UpdateState
import app.chaiapp.feature.update.Updater
import app.chaiapp.feature.update.isNewer
import app.chaiapp.feature.update.releaseOf
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val FILE = "https://github.com/dumahuch/ChaiApp/releases/download/v0.4/ChaiApp-0.4.apk"

private fun answer(tag: String = "v0.4", url: String = FILE, size: Int = 3) =
    """{"tag_name":"$tag","assets":[{"browser_download_url":"$url","size":$size}]}"""

@RunWith(RobolectricTestRunner::class)
class UpdateTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var latest: () -> String? = { answer() }
    private var bytes = byteArrayOf(1, 2, 3)
    private var asked = 0
    private var time = 100L * 24 * 60 * 60 * 1000

    private val source = object : ReleaseSource {
        override fun latest(): String? {
            asked++
            return this@UpdateTest.latest()
        }

        override fun load(url: String, into: File, progress: (Long) -> Unit) {
            into.writeBytes(bytes)
            progress(bytes.size.toLong())
        }
    }

    private fun updater(current: String = "0.3", suits: Boolean = true) =
        Updater(app, CoroutineScope(Dispatchers.Unconfined), current, source, { time }) { _, _ -> suits }

    private fun Updater.settled(): UpdateState {
        val end = System.nanoTime() + 5_000_000_000
        while (state.value is UpdateState.Checking || state.value is UpdateState.Loading) {
            check(System.nanoTime() < end) { "не дождались: ${state.value}" }
            Thread.sleep(5)
        }
        return state.value
    }

    @After
    fun forget() {
        app.getSharedPreferences("update", 0).edit().clear().commit()
    }

    @Test
    fun versionsAreComparedByNumbers() {
        assertTrue(isNewer("0.10", "0.9"))
        assertTrue(isNewer("1.0", "0.3"))
        assertTrue(isNewer("0.3.1", "0.3"))
        assertFalse(isNewer("0.3", "0.3"))
        assertFalse(isNewer("0.2", "0.3"))
        assertFalse(isNewer("abc", "0.3"))
    }

    @Test
    fun onlyOwnFilesAreTaken() {
        assertEquals("0.4", releaseOf(answer())?.version)
        assertNull(releaseOf(answer(url = "https://example.com/ChaiApp-0.4.apk")))
        assertNull(releaseOf(answer(url = FILE.removeSuffix(".apk") + ".zip")))
        assertNull(releaseOf(answer(tag = "nightly")))
        assertNull(releaseOf("не то"))
    }

    @Test
    fun asksOnceADayAndRemembersWhatItFound() {
        val first = updater()
        first.checkDaily()
        assertTrue(first.settled() is UpdateState.Found)
        val second = updater()
        second.checkDaily()
        assertEquals(1, asked)
        assertEquals("0.4", second.state.value.found?.version)
        time += 25L * 60 * 60 * 1000
        second.checkDaily()
        second.settled()
        assertEquals(2, asked)
        // Уже обновились: найденное раньше не предлагается
        assertEquals(UpdateState.Idle, updater("0.4").state.value)
    }

    @Test
    fun noReleaseAndNoNetworkAreDifferent() {
        latest = { null }
        assertEquals(UpdateState.Latest, updater().also { it.check() }.settled())
        latest = { throw IOException() }
        assertEquals(UpdateState.NoNet, updater().also { it.check() }.settled())
    }

    @Test
    fun downloadsAndRefusesBrokenFile() {
        val updater = updater().also { it.check() }
        updater.settled()
        updater.download()
        assertTrue(updater.settled() is UpdateState.Ready)
        bytes = byteArrayOf(1)
        updater.download()
        assertTrue(updater.settled() is UpdateState.Failed)
    }

    @Test
    fun foreignFileIsRefused() {
        val updater = updater(suits = false).also { it.check() }
        updater.settled()
        updater.download()
        assertTrue(updater.settled() is UpdateState.Failed)
    }

    @Test
    fun closedSheetIsNotOfferedAgain() {
        val updater = updater().also { it.check() }
        updater.settled()
        updater.tap()
        assertTrue(updater.open.value)
        updater.close()
        assertEquals("0.4", updater().offeredVersion.value)
    }
}
