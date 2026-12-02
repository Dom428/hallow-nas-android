# Hallow NAS for Android: no reflection-based serialisation (its own small JSON reader), so the defaults are enough.
# Release builds drop debug/verbose/info log calls; the app never logs addresses, container names or log lines.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
