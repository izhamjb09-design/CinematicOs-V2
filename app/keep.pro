# Class names stay readable in crash reports
-dontobfuscate
-dontwarn java.lang.management.**
# The speech library reads these classes from native code
-keep class com.k2fsa.sherpa.onnx.** { *; }
