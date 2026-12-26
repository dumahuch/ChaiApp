package app.chaiapp

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Дверь «Поделиться»: наружу торчит только она, дальше проходит один адрес. */
@RunWith(RobolectricTestRunner::class)
class ShareTest {
    private fun passed(intent: Intent): String? {
        val activity = Robolectric.buildActivity(ShareActivity::class.java, intent).create().get()
        assertTrue(activity.isFinishing)
        val next = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, next.component!!.className)
        return next.getStringExtra(MainActivity.SHARED_LINK)
    }

    @Test
    fun onlyTheAddressGoesThrough() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        assertEquals("https://shop.example/a", passed(Intent(send).putExtra(Intent.EXTRA_TEXT, "Лун Цзин https://shop.example/a")))
        assertEquals("", passed(Intent(send).putExtra(Intent.EXTRA_TEXT, "Лун Цзин")))
        assertEquals("", passed(send))
        assertEquals("", passed(Intent(Intent.ACTION_VIEW).putExtra(Intent.EXTRA_TEXT, "https://shop.example/a")))
    }
}
