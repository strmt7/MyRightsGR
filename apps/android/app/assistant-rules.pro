# LiteRT-LM 0.21 looks up sampler and thinking getters and streaming callbacks by
# name through JNI. Missing methods abort the process in nativeCreateConversation
# before Kotlin can handle a failure. Only the optional assistant uses this bridge.
-keep class com.google.ai.edge.litertlm.** { *; }
# The optional Play split is resolved by its stable entry point.
-keep class gr.myrights.conversation.LiteRtEngine { public <init>(); *; }
-keep interface gr.myrights.app.ui.ConversationEngine { *; }
