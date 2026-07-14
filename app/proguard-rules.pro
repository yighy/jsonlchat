# Most libraries (Compose, kotlinx-serialization, DataStore) ship their own
# consumer R8 rules; only project-specific rules belong here.

# @Serializable models: keep serializers resolved reflectively as a safety
# net (List<Message> decoding is compile-time resolved, but this guards
# against future polymorphic use).
-keepclassmembers class com.yighy.jsonlchat.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.yighy.jsonlchat.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
