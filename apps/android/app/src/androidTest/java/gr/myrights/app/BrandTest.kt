package gr.myrights.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class BrandTest {
    @Test fun installedIconMatchesTheInAppMarkAndEmblemFitsTheSafeCircle() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = app.packageManager
        val launch = requireNotNull(pm.getLaunchIntentForPackage(app.packageName))
        val icon = AppCompatResources.getDrawable(app, R.mipmap.ic_rights_portico) as AdaptiveIconDrawable
        val size = 216
        fun draw(drawable: Drawable): Bitmap {
            val bitmap = createBitmap(size, size)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))
            return bitmap
        }
        assertEquals(R.mipmap.ic_rights_portico, app.applicationInfo.icon)
        val expected = draw(icon)
        assertTrue(expected.sameAs(draw(pm.getActivityIcon(launch))))
        assertTrue(expected.sameAs(draw(pm.getApplicationIcon(app.packageName))))
        if (Build.VERSION.SDK_INT >= 33) assertNotNull(icon.monochrome)
        val pixels = draw(icon.foreground)
        val center = (size - 1) / 2.0
        var left = size
        var right = -1
        var top = size
        var bottom = -1
        for (x in 0 until size) for (y in 0 until size) {
            if ((pixels[x, y] ushr 24) < 128) continue
            assertTrue("Outside adaptive icon safe area", hypot(x - center, y - center) <= 67)
            left = minOf(x, left)
            right = maxOf(x, right)
            top = minOf(y, top)
            bottom = maxOf(y, bottom)
        }
        assertTrue(right - left > 90 && bottom - top > 90)
        assertTrue(abs(left + right - 2 * center) <= 2)
        assertTrue(abs(top + bottom - 2 * center) <= 2)
    }
}
