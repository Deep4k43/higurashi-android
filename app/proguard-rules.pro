-dontwarn kotlinx.serialization.**
-keep class dev.sevenmod.higurashi.** { *; }
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable <fields>;
}
