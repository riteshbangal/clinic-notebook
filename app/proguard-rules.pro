# Room, Compose, Navigation and Parcelize ship their own consumer R8 rules.

# LiteRT-LM calls back into Kotlin classes from native code (JNI) and reads @Tool annotations
# reflectively, so keep its classes intact in release builds.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
