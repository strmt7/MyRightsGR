package gr.myrights.app

import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingDeviceTest {
    @Test fun greekFirstRunAndSettings() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MyRightsApplication
        assumeTrue(app.packageName.endsWith(".debug") && app.vaultStore.loadCases().isEmpty())
        app.vaultStore.setOnboardingAccepted(false)
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue(device.wait(Until.hasObject(By.textContains("112")), 20_000))
            it.onActivity { activity ->
                val blocked = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
                assertTrue(blocked == app.vaultStore.isFlagSecureEnabled())
            }
            device.wait(Until.findObject(By.text("112")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Άμεση βοήθεια")), 10_000))
            device.pressBack()
            device.wait(Until.findObject(By.textContains("Το κατάλαβα")), 10_000)!!.click()
            device.wait(Until.findObject(By.text("Δέματα")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Δεν ξέρω")), 10_000))
            device.pressBack()
            assertTrue(device.wait(Until.hasObject(By.text("Τι σας απασχολεί;")), 10_000))
            device.wait(Until.findObject(By.text("Φάκελοι")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Οι φάκελοί μου")), 10_000))
            device.wait(Until.findObject(By.text("Φορείς")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Φορείς και υπηρεσίες")), 10_000))
            device.wait(Until.findObject(By.text("Ρυθμίσεις")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.textContains("Google Play")), 12_000))
            assertTrue(app.vaultStore.isOnboardingAccepted())
            device.wait(Until.findObject(By.text("Δικαιώματα Pro")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Τι περιλαμβάνει το Pro")), 10_000))
            device.pressBack()
        }
    }
}
