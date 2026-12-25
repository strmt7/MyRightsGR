-keepattributes *Annotation*
-keepclassmembers class ** {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class gr.myrights.domain.**$$serializer { *; }
-dontwarn com.google.crypto.tink.**
