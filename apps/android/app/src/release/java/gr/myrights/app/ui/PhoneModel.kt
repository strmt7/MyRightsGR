package gr.myrights.app.ui

import android.content.Context

/** Public builds keep the reviewed routing boundary and ship without model weights. */
internal object PhoneModel {
    fun available(context: Context) = false
    suspend fun topic(context: Context, history: List<String>, topics: List<Sector>): String? = null
}
