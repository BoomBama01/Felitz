# WordMind IME & Offline Phonetic Engine ProGuard / R8 Keep Rules

-keep public class * extends android.inputmethodservice.InputMethodService
-keep public class com.example.wordmind.ime.WordMindInputMethodService { *; }
-keep public class com.example.MainActivity { *; }

-keep class com.example.felik.engine.** { *; }
-keep class com.example.wordmind.settings.** { *; }
-keep class com.example.wordmind.clipboard.ClipboardEntry { *; }

-keepclassmembers class * extends android.view.View {
    void set*(***);
    *** get*();
}

-dontwarn java.lang.invoke.StringConcatFactory

