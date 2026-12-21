# 卡喵TV助手 混淆规则
#
# 原则：先**不加**兜底 keep，靠真实 release 包的冒烟测试去证明没被裁掉；
# 只有测试暴露出问题才补一条在这里，并写明为什么。
# 之前 release 一直是 isMinifyEnabled = false，规则文件等于没生效。

# 崩溃栈要有行号，否则线上报错只有一堆 a.b.c
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 注解/泛型签名（Compose、协程、okhttp 自带的 consumer rules 不用重复写）
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# dadb 走 socket 协议，不涉及反射。这里只钉住会被按类名使用的入口，
# 避免以后有人改成 Class.forName 时静默失效。
-keep class dadb.Dadb { public static *; }
