# 保留 JNI 桥接类与 native 方法名，避免 R8 剥离导致本地推理失效
-keep class com.yunke.ainote.llm.LlmEngine { *; }
-keepclassmembers class com.yunke.ainote.llm.LlmEngine {
    native <methods>;
}

# Room 实体与 DAO 保留
-keep class com.yunke.ainote.data.** { *; }

# 保留枚举常量名与 values/valueOf，避免 R8 重命名后 valueOf 反查失败
-keepclassmembers enum com.yunke.ainote.settings.ChannelType {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# 四大组件：Manifest 反射实例化，保留类名与无参构造
-keep class com.yunke.ainote.widget.NoteWidgetProvider
-keep class com.yunke.ainote.reminder.ReminderReceiver
-keep class com.yunke.ainote.floatpad.FloatPadService

# 保留注解与泛型签名
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
