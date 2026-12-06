# Java serialization
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Bundled on-device toolchains (K2, IntelliJ platform, JDT/ECJ, D8/R8, apksig, ASM)
-keep class org.jetbrains.kotlin.** { public protected *; <init>(...); volatile <fields>; }
-keep class org.jetbrains.kotlin.cli.common.arguments.** { *; }
-keep class org.jetbrains.** { public protected *; <init>(...); volatile <fields>; }
-keep class com.intellij.** { public protected *; <init>(...); volatile <fields>; }
-keep class org.eclipse.jdt.** { public protected *; <init>(...); volatile <fields>; }
-keep class org.eclipse.core.** { public protected *; <init>(...); volatile <fields>; }
-keep class org.eclipse.osgi.** { public protected *; <init>(...); volatile <fields>; }
-keep class !com.android.tools.r8.internal.**,com.android.tools.r8.** { public protected *; <init>(...); volatile <fields>; }
-keep class com.android.tools.build.** { public protected *; <init>(...); volatile <fields>; }
-keep class com.android.apksig.** { public protected *; <init>(...); volatile <fields>; }
-keep class org.objectweb.asm.** { public protected *; <init>(...); volatile <fields>; }
-keep class kotlin.reflect.** { *; }
-keep class kotlin.jvm.internal.** { public protected *; <init>(...); volatile <fields>; }
-keep class kotlin.Metadata { *; }

# ART compat shims & forked compiler worker
-keep class dev.minimalide.compat.** { public protected *; <init>(...); volatile <fields>; }
-keep class dev.minimalide.app.daemon.** { public protected *; <init>(...); volatile <fields>; }
-keep class javax.** { *; }

# Reflection-sensitive libraries
-keep class org.bouncycastle.jcajce.** { *; }
-keep class org.bouncycastle.jce.** { *; }
-keep class org.bouncycastle.x509.** { *; }
-keep class kotlin.metadata.** { public protected *; <init>(...); volatile <fields>; }
-keep class com.github.benmanes.caffeine.cache.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class org.intellij.** { public protected *; <init>(...); volatile <fields>; }
-keep class org.jdom.** { public protected *; <init>(...); volatile <fields>; }

-dontwarn org.jetbrains.**
-dontwarn com.intellij.**
-dontwarn org.eclipse.**
-dontwarn com.android.tools.**
-dontwarn com.android.apksig.**
-dontwarn com.google.**
-dontwarn kotlinx.**
-dontwarn org.objectweb.asm.**
-dontwarn javax.**
-dontwarn sun.**
-dontwarn org.w3c.**
-dontwarn org.xml.sax.**
-dontwarn org.slf4j.**
-dontwarn io.opentelemetry.**
-dontwarn java.lang.module.**
-dontwarn org.apache.xerces.**

-keepattributes SourceFile,LineNumberTable
-keeppackagenames dev.minimalide.**