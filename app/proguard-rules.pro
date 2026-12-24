-dontwarn org.commonmark.ext.gfm.strikethrough.Strikethrough

# Android 5.1: its compiler gets some of the low-level calls wrong that R8 puts instead of these
-keepclassmembers class * {
	static final java.util.concurrent.atomic.Atomic*FieldUpdater *;
}
# So that the reports of errors can be read
-dontobfuscate
