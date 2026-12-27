package gr.myrights.app

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Greek selectors need the app language, which can survive clearing the test
 * vault. Read it with a live AppCompat host so pre-33 storage is loaded too.
 * Only call from tests which have checked the disposable-vault argument.
 */
internal fun greekScenario(test: (ActivityScenario<MainActivity>) -> Unit) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    check(instrumentation.targetContext.packageName.endsWith(".debug"))
    check(InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
        lateinit var initial: LocaleListCompat
        scenario.onActivity { initial = AppCompatDelegate.getApplicationLocales() }
        fun applyLocales(locales: LocaleListCompat) {
            instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(locales) }
            instrumentation.waitForIdleSync()
        }
        try {
            if (initial.get(0)?.language != "el") applyLocales(LocaleListCompat.forLanguageTags("el"))
            test(scenario)
        } finally {
            if (AppCompatDelegate.getApplicationLocales() != initial) applyLocales(initial)
        }
    }
}
