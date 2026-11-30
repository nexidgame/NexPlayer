# Media3 / Compose membawa consumer rules sendiri. Tambahkan aturan khusus di sini bila perlu.
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}
