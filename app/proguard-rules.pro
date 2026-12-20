# Keep Hallstat data models and JSON parsing classes
-keep class com.medusko.hallstat.model.** { *; }
-keep class com.medusko.hallstat.data.PowerwallClient$* { *; }
-keep class com.medusko.hallstat.data.TeslaLanScanner { *; }
-keep class org.json.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
