# ProGuard rules for the release build. Minification is off by default
# (see app/build.gradle.kts), so this file only needs the rules that
# keep the app working when it is ever turned on.

# WebView JS bridges are called by name from injected JavaScript.
-keepclassmembers class com.jarbi.musemulti.session.SessionActivity$* {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.jarbi.musemulti.session.SessionActivity {
    @android.webkit.JavascriptInterface <methods>;
}
