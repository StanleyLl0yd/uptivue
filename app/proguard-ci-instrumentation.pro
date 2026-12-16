# The external AndroidJUnitRunner references tracing APIs after app shrinking.
-keep class androidx.tracing.Trace { public *; }
# Shared Kotlin runtime is excluded from the separately shrunk test APK.
-keep class kotlin.** { *; }
# White-box storage fault fixtures are linked against the separately shrunk app.
-keep class com.sl.uptivue.data.EvidenceDatabase { *; }
-keep class com.sl.uptivue.data.TestEvidenceDao { *; }
-keep class com.sl.uptivue.data.TestEvidenceRow { *; }
-keep class androidx.room.Room { *; }
-keep class androidx.room.RoomDatabase { *; }
-keep class androidx.room.RoomDatabase$Builder { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class androidx.room.RoomDatabaseKt { *; }
-keep class androidx.sqlite.db.SupportSQLiteDatabase { *; }
-keep class androidx.sqlite.db.SupportSQLiteOpenHelper { *; }
-keep class com.sl.uptivue.data.SettingsSerializer { *; }
-keep class com.sl.uptivue.data.SettingsRepository { *; }
-keep class com.sl.uptivue.data.ThemePreference { *; }
-keep class androidx.datastore.core.DataStoreFactory { *; }
-keep class androidx.datastore.core.CorruptionException { *; }
-keep class androidx.datastore.core.DataStore { *; }

-keep class com.sl.uptivue.data.system.PowerSnapshotDao { *; }
-keep class com.sl.uptivue.data.system.PowerSnapshotRow { *; }

# Preserve the exact migration getter used by the separately shrunk test APK.
-keep class com.sl.uptivue.data.system.PowerSnapshotStoreKt {
    public static androidx.room.migration.Migration getPOWER_SNAPSHOT_MIGRATION();
}

# Exact white-box receipt types and migration entry point, CI instrumentation only.
-keep class com.sl.uptivue.data.CallbackReceiptDao { *; }
-keep class com.sl.uptivue.data.CallbackReceiptRow { *; }
-keep class com.sl.uptivue.data.ReceiptSave { *; }
-keep class com.sl.uptivue.data.CallbackReceiptStoreKt {
    public static androidx.room.migration.Migration getCALLBACK_RECEIPT_MIGRATION();
}

# Read-only combined history fixtures, CI instrumentation only.
-keep class com.sl.uptivue.data.TimelineDao { *; }
-keep class com.sl.uptivue.data.TimelineRow { *; }
-keep class com.sl.uptivue.data.RetainedSourcePoint { *; }
