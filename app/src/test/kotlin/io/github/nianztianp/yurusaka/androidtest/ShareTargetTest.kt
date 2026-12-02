package io.github.nianztianp.yurusaka.androidtest

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app is offered in other apps' share sheet and text-selection menu (so a copied place name opens a search). */
@RunWith(RobolectricTestRunner::class)
class ShareTargetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun handlers(action: String, mime: String) = context.packageManager
        .queryIntentActivities(Intent(action).setType(mime), 0)
        .map { it.activityInfo.name }

    @Test fun sharedPlainTextCanBeSentToTheApp() {
        assertTrue(handlers(Intent.ACTION_SEND, "text/plain").contains("io.github.nianztianp.yurusaka.MainActivity"))
    }

    @Test fun selectedTextCanBeSentToTheApp() {
        assertTrue(handlers(Intent.ACTION_PROCESS_TEXT, "text/plain").contains("io.github.nianztianp.yurusaka.MainActivity"))
    }

    @Test fun otherSharedTypesAreNotClaimed() {
        assertTrue(!handlers(Intent.ACTION_SEND, "image/png").contains("io.github.nianztianp.yurusaka.MainActivity"))
    }
}
