# PulseLens Heart Rate Monitor ProGuard / R8 rules
-keepclassmembers class * extends androidx.room.RoomDatabase {
    void <init>();
}
-keepattributes Signature,InnerClasses,EnclosingMethod
