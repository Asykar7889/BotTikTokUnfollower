# Components instantiated by the system via the manifest
-keep class com.local.tiktokunfollower.service.TikTokUnfollowService { *; }
-keep class com.local.tiktokunfollower.service.FloatingControlOverlay { *; }
-keep class com.local.tiktokunfollower.service.AutomationNotificationHelper { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.accessibilityservice.AccessibilityService { *; }
