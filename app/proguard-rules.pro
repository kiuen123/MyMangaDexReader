# Keep line numbers for crash debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Gson & JSON serialization models
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

-keep class com.example.mymangadexreader.data.model.** { *; }
-keep class com.example.mymangadexreader.data.api.UpdateReadMarkersRequest { *; }
-keep class com.example.mymangadexreader.data.api.MangaDetailResponse { *; }
-keep class com.example.mymangadexreader.data.ReadingHistoryEntry { *; }
-keep class com.example.mymangadexreader.data.DownloadedChapterInfo { *; }
-keep class com.example.mymangadexreader.data.BackupPreferencesData { *; }
-keep class com.example.mymangadexreader.data.BackupPayload { *; }
-keep class com.example.mymangadexreader.data.SavedFilterPreset { *; }
-keep class com.example.mymangadexreader.data.local.** { *; }
-keep class com.example.mymangadexreader.data.secret.** { *; }

# Room & Hilt
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keepclassmembers class * {
    @dagger.hilt.android.lifecycle.HiltViewModel <init>(...);
}

# Retrofit & OkHttp
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**

# WorkManager Workers
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Tink / EncryptedSharedPreferences
-dontwarn com.google.crypto.tink.**
