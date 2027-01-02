# Oistars Billing — ProGuard / R8 Rules
# Reference: https://developer.android.com/build/shrink-code
# Additional guide: docs/PROGUARD_R8.md

# --- Stack trace & debugging hygiene ---
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# --- Strip verbose/debug Android logs in release builds ---
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# --- Kotlin & Coroutines ---
-dontwarn kotlin.**
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# --- App data models (Room entities & UI state) ---
-keep class com.example.data.model.** { *; }
-keep class com.example.util.PayoutStatus { *; }
-keep class com.example.util.PayoutDestinationInfo { *; }
-keep class com.example.util.PayoutScheduleInfo { *; }
-keep class com.example.util.RecentPayoutItem { *; }
-keep class com.example.util.BackendHealth { *; }
-keep class com.example.util.CurrencyBalance { *; }
-keep class com.example.util.StripeAccountBalance { *; }
-keep class com.example.util.IngAccountBalance { *; }
-keep class com.example.util.BalanceSourceResult { *; }
-keep class com.example.util.BalancesSnapshot { *; }
-keep class com.example.util.Ponto* { *; }
-keep class com.example.util.BackupSnapshot { *; }
-keep class com.example.util.RestoreSummary { *; }
-keep class com.example.util.StripeCheckoutClient$CheckoutResult { *; }
-keep class com.example.util.StripeCheckoutClient$PaymentLinkResult { *; }

# --- ZXing QR generation ---
-keep class com.google.zxing.qrcode.** { *; }
-keep class com.google.zxing.common.** { *; }
-dontwarn com.google.zxing.**

# --- Room Database ---
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# --- Moshi JSON codegen & reflection ---
-keepclasseswithmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-dontwarn com.squareup.moshi.**

# --- Retrofit & OkHttp ---
-dontwarn retrofit2.**
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- AndroidX Lifecycle & ViewModel ---
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}

# --- Jetpack Compose ---
-keepclassmembers class * extends androidx.compose.runtime.State { *; }

# --- Firebase / App Check ---
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# --- BuildConfig safety ---
-keep class com.example.BuildConfig {
    public static final java.lang.String CHECKOUT_BACKEND_URL;
    public static final java.lang.String STRIPE_PUBLISHABLE_KEY;
    public static final java.lang.String APPLICATION_ID;
    public static final java.lang.String BUILD_TYPE;
    public static final int VERSION_CODE;
    public static final java.lang.String VERSION_NAME;
}
