# Keep Android components referenced from AndroidManifest.xml
-keep public class com.smolkat.tickflow.MainActivity { *; }
-keep public class com.smolkat.tickflow.service.TimerService { *; }
-keep public class com.smolkat.tickflow.receiver.TimerAlarmReceiver { *; }
-keep public class com.smolkat.tickflow.receiver.TimerActionReceiver { *; }

# Keep custom views inflated from XML or created dynamically
-keepclassmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Remove verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
