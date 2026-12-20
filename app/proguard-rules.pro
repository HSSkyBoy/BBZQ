# ==========================================
# R8 / ProGuard Configuration for BBZQ
# ==========================================

# 1. Basic attributes and line-number recovery
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 2. Optimization strategy (-allowaccessmodification is already in proguard-android-optimize.txt)
-repackageclasses ''

# 3. Xposed / LibXposed entry point
# Xposed loads this class by name from META-INF/xposed/java_init.list
-keep,allowoptimization class io.github.bbzq.BbzqModule {
    <init>();
    void onModuleLoaded(io.github.libxposed.api.XposedModuleInterface$ModuleLoadedParam);
    void onPackageLoaded(io.github.libxposed.api.XposedModuleInterface$PackageLoadedParam);
}

# Narrowed to the single reflection entry called by NPatchRemoteClient.kt
-keep class io.github.libxposed.service.XposedServiceHelper {
    static void onBinderReceived(android.os.IBinder);
}
-dontwarn io.github.libxposed.**

# 4. OkHttp optional JSSE platform (other OkHttp/Okio/Conscrypt/BouncyCastle rules come from okhttp consumer rules)
-dontwarn org.openjsse.**

# 5. Shizuku (ShizukuProvider is kept by AAPT2 manifest; BinderContainer by provider consumer rules)
# Narrowed to the single private reflection entry called by RootUtils.kt
-keepclassmembers class rikka.shizuku.Shizuku {
    private static *** newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
