# Names stay as written, so a crash still reads plainly. The speed comes from R8's inlining and shrinking, not from short
# names.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# What's saved is read back through these. A class R8 trimmed would come back as an empty list, with no error.
-keep @kotlinx.serialization.Serializable class app.kompakt.bible.** { *; }
-keep class app.kompakt.bible.**$$serializer { *; }
