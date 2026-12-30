# ProGuard & R8 Guide — Oistars Billing

This guide explains the shrinking, optimization, and obfuscation rules configured in [app/proguard-rules.pro](../app/proguard-rules.pro).

---

## Overview

Android builds use **R8** (the successor to ProGuard) to:
- **Shrink** unused code and resources, reducing APK/AAB size.
- **Optimize** bytecode for runtime performance.
- **Obfuscate** class, method, and field names to make reverse-engineering harder.
- **Strip verbose logs** (`Log.v`, `Log.d`, `Log.i`) from release builds.

---

## What Is Kept in `app/proguard-rules.pro`

| Component | Why Rules Are Required |
| :--- | :--- |
| **Stack Trace Attributes** (`SourceFile`, `LineNumberTable`) | Keeps crash reports readable while hiding original file names via `-renamesourcefileattribute SourceFile`. |
| **Room Entities & DAOs** (`com.example.data.model.**`) | Preserves database schema mapping, generated `*Database_Impl` classes, and DAO proxies. |
| **Payout Models** (`PayoutStatus`, `PayoutDestinationInfo`, etc.) | Keeps client-side payout DTOs intact for JSON parsing and UI state. |
| **Moshi / Retrofit / OkHttp** | Retains `@JsonClass`, `@Json`, `@retrofit2.http.*` annotations and suppresses benign optional-dependency warnings. |
| **Kotlin Coroutines & Lifecycle** | Preserves `ViewModel` / `AndroidViewModel` constructors and coroutine internal dispatchers. |
| **Log Stripping** | Removes `Log.v`, `Log.d`, and `Log.i` calls in release APKs to prevent accidental runtime leakage. |
| **BuildConfig** | Keeps only non-secret public fields referenced by the app. |

---

## Enabling R8 in Release Builds

In [app/build.gradle.kts](../app/build.gradle.kts), release shrinking is currently kept off (`isMinifyEnabled = false`) for rapid prototyping. Before publishing to Google Play:

```kotlin
buildTypes {
  release {
    isMinifyEnabled = true
    isShrinkResources = true
    proguardFiles(
      getDefaultProguardFile("proguard-android-optimize.txt"),
      "proguard-rules.pro"
    )
    signingConfig = signingConfigs.getByName("release")
  }
}
```

### Verify After Enabling
1. Build a release bundle/APK:
   ```bash
   ./gradlew :app:bundleRelease
   ```
2. Check the generated mapping file at:
   ```
   app/build/outputs/mapping/release/mapping.txt
   ```
3. Smoke-test all core flows on a real device:
   - Dashboard metrics & Payout Destination dialog (IBAN validation + refresh)
   - Creating/editing clients and invoices (Room read/write)
   - Exporting PDF invoice and sharing via email (`FileProvider`)
   - Launching Stripe Checkout (`Pay with Stripe`)

---

## Uploading De-obfuscation Mapping Files

Always upload `mapping.txt` to **Google Play Console** (under **App bundle explorer → Downloads → ReTrace mapping file**) or your crash reporter so stack traces stay readable.

> [!IMPORTANT]
> Never commit `mapping.txt`, signing keystores, or real `.env` files to version control.
