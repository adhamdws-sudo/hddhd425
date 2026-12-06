# Keep Firestore / Firebase data models and annotations
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

# Keep Jetpack Credential Manager & Google Identity classes
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Keep Media3 ExoPlayer classes
-keep class androidx.media3.** { *; }
