package gr.myrights.app.ui

import android.content.Context
import gr.myrights.conversation.LiteRtEngine

internal const val engineAvailable = true
internal fun newConversationEngine(@Suppress("UNUSED_PARAMETER") context: Context): ConversationEngine = LiteRtEngine()
