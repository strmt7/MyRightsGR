package gr.myrights.app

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
        app.vaultStore.setOnboardingAccepted(false)
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue(device.wait(Until.hasObject(By.textContains("112")), 20_000))
            device.wait(Until.findObject(By.textContains("Κατανόησα")), 10_000)!!.click()
            device.wait(Until.findObject(By.text("Ρυθμίσεις")), 10_000)!!.click()
            assertTrue(device.wait(Until.hasObject(By.textContains("Google Play")), 12_000))
            assertTrue(app.vaultStore.isOnboardingAccepted())
        }
    }
}
