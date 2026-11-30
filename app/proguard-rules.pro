# Strip debug/verbose logging from release so no customer data is logged.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
# Room, Hilt and WorkManager ship their own consumer rules.
