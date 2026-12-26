package gr.myrights.app.billing

import android.app.Activity
import android.app.Application
import android.os.Bundle
import gr.myrights.app.MainActivity

/** Reconcile pending payments on return to the app, never on Play's own proxy activity. */
internal class BillingLifecycle(private val refresh: () -> Unit) : Application.ActivityLifecycleCallbacks {
    override fun onActivityResumed(activity: Activity) {
        if (activity is MainActivity) refresh()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
