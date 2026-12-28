# IncognitAll release hardening rules.
#
# AndroidX, Hilt, GeckoView, OkHttp, Tink, DataStore, Compose, and CoreUI publish their own
# consumer rules. Keeping their complete package trees here would disable most R8 shrinking and
# obfuscation, so this file deliberately contains only app-specific privacy requirements.

# Preserve generic signatures and runtime annotations used by Kotlin and generated DI code.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# Do not retain original source filenames or line-number tables in release artifacts.
-renamesourcefileattribute SourceFile

# Remove debug and verbose logging calls from optimized release builds.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static boolean isLoggable(...);
}

# Optional TLS providers probed reflectively by OkHttp are not required for the Android platform
# provider used by this application.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Protection levels, cookie policies, and search engines are persisted by their enum constant
# name. R8 renames enum constants by default, which would silently reset a stored security
# setting to its default after a release build changes. Keep the names of the persisted enums.
-keepclassmembers enum com.tony.incognitall.domain.model.ProtectionLevel { *; }
-keepclassmembers enum com.tony.incognitall.domain.model.CookieBlockingMode { *; }
