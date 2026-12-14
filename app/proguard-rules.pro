# Yixiang keeps no reflection-based serialization; the core rules are pure Kotlin.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Pikafish is executed as a separate process, so there are no JNI entry points to keep.
