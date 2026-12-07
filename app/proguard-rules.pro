# P1-10：release 开启 R8（isMinifyEnabled + isShrinkResources），本文件为必要的 keep 规则。
# ZXing / CameraX / DataStore 均无反射调用，一般无需额外规则。

# ---- kotlinx.serialization（1.7.3）----
# 说明：kotlinx-serialization-core 自带 consumer 规则（META-INF/proguard/kotlinx-serialization-common.pro），
# 与下面前四段同款；此处显式声明作双保险，防止未来打包链剥离嵌入规则。
# 反射式 serializer() 查找（含命名 Companion）不会被 R8 静态保留，必须显式 keep：

# 保留 @Serializable 类的 Companion 字段（命名 Companion 场景经 getDeclaredClasses 查找）
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# 保留 Companion（默认/命名）上的 serializer(...) 工厂方法
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# 保留 @Serializable object 的 INSTANCE.serializer()
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable / @Polymorphic 注解在运行时参与多态序列化，必须保留
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# 官方经典写法（双保险）：保留 @Serializable 类的 Companion/INSTANCE/serializer(...)
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class **.*$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# 部分 ProGuard/R8 优化会破坏 **$$serializer 的 descriptor 字段字节码（kotlinx.serialization#2719）
-keepclassmembers public class **$$serializer {
    private ** descriptor;
}

# 序列化核心在无 java.lang.ClassValue 的平台（Android）会引用该类，仅告警可忽略
-dontwarn kotlinx.serialization.internal.ClassValueReferences
-dontnote kotlinx.serialization.**

# 既有告警屏蔽（slf4j 仅被间接引用，Android 端不使用），保留
-dontwarn org.slf4j.**
