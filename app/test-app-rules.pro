# Only for the "releaseTest" build that on-device tests run against: the test framework
# needs Kotlin library code the shrunk release app doesn't use itself.
-keep class kotlin.** { *; }
-dontwarn kotlin.**
-keep class androidx.tracing.** { *; }
-keep class androidx.concurrent.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.core.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
-keep class androidx.compose.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class androidx.activity.** { *; }
# The media tests drive Media3 Transformer directly (making a test video from a picture).
-keep class androidx.media3.** { *; }
# The video-fit test drives the zoom library directly.
-keep class me.saket.telephoto.** { *; }
-keep class pl.droidsonroids.gif.** { *; }
# The screenshot test stands in a made-up library and opens it without signing in.
-keep class io.github.drtron1c.cloudphotos.photos.PhotosApi { *; }
-keepclassmembers class io.github.drtron1c.cloudphotos.ui.MainViewModel { *** openForPreview*(...); }
-keepclassmembers class io.github.drtron1c.cloudphotos.AppGraph { *** setPhotos*(...); *** getPhotos*(...); }
# The screenshot test writes camera details into its made-up photos.
-keep class androidx.exifinterface.** { *; }
# The hidden-items test builds album lists directly.
-keep class io.github.drtron1c.cloudphotos.photos.** { *; }
# The device-gallery test loads thumbnails through the image library directly.
-keep class coil3.** { *; }
# (A name Coil only uses on other platforms; on Android it's Context.)
-dontwarn coil3.PlatformContext
