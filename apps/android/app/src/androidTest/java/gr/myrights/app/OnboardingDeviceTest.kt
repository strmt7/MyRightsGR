package gr.myrights.app

import android.view.WindowManager
import androidx.lifecycle.Lifecycle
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
        app.vaultStore.setScreenshotProtection(true)
        app.vaultStore.setOnboardingAccepted(false)
        greekScenario {
            assertTrue(device.wait(Until.hasObject(By.textContains("112")), 20_000))
            it.onActivity { activity ->
                val blocked = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
                assertTrue(blocked)
            }
            device.wait(Until.findObject(By.text("112")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Άμεση βοήθεια")), 10_000))
            device.pressBack()
            requireNotNull(device.wait(Until.findObject(By.text("Συνέχεια")), 10_000)).click()
            assertTrue(device.wait(Until.hasObject(By.text("Έλαβα γνώση")), 10_000))
            assertTrue(!app.vaultStore.isOnboardingAccepted())
            device.pressBack()
            assertTrue(device.wait(Until.gone(By.text("Έλαβα γνώση")), 10_000))
            assertTrue(!app.vaultStore.isOnboardingAccepted())
            requireNotNull(device.wait(Until.findObject(By.text("Συνέχεια")), 10_000)).click()
            assertTrue(device.wait(Until.hasObject(By.text("Έλαβα γνώση")), 10_000))
            it.recreate()
            requireNotNull(device.wait(Until.findObject(By.text("Έλαβα γνώση")), 10_000)).click()
            device.wait(Until.findObject(By.text("Αποστολές δεμάτων")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Δεν γνωρίζω")), 10_000))
            device.pressBack()
            assertTrue(device.wait(Until.hasObject(By.text("Τι χρειάζεστε;")), 10_000))
            device.wait(Until.findObject(By.text("Υποθέσεις")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Οι υποθέσεις μου")), 10_000))
            device.wait(Until.findObject(By.text("Φορείς")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Φορείς και υπηρεσίες")), 10_000))
            device.wait(Until.findObject(By.text("Ρυθμίσεις")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.textContains("Google Play")), 12_000))
            assertTrue(app.vaultStore.isOnboardingAccepted())
            // The accessibility class of a Compose switch varies across Android versions.
            fun protection(checked: Boolean) = By.checkable(true).checked(checked)
                .hasDescendant(By.text("Αποκλεισμός στιγμιότυπων οθόνης"))
            requireNotNull(device.wait(Until.findObject(protection(true)), 8_000)).click()
            assertTrue(device.wait(Until.hasObject(protection(false)), 8_000))
            it.onActivity { activity ->
                assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0)
            }
            it.moveToState(Lifecycle.State.STARTED)
            it.onActivity { activity ->
                assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            }
            it.moveToState(Lifecycle.State.RESUMED)
            assertTrue(!app.vaultStore.screenshotProtection())
            it.recreate()
            requireNotNull(device.wait(Until.findObject(protection(false)), 8_000)).click()
            assertTrue(device.wait(Until.hasObject(protection(true)), 8_000))
            assertTrue(app.vaultStore.screenshotProtection())
            device.wait(Until.findObject(By.text("Δικαιώματα Pro")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.text("Τι περιλαμβάνει το Pro")), 10_000))
            device.pressBack()
        }
    }
}
