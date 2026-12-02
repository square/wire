# The Wire runtime finds these members and types by name or by class identity.

# The reflective adapters read the Wire annotations on generated messages at runtime.
# They also find the subclasses of a sealed oneof with Class.getDeclaredClasses(), which needs InnerClasses and EnclosingMethod.
-keepattributes RuntimeVisibleAnnotations,InnerClasses,EnclosingMethod

# ProtoAdapter.get(Class) reads the ADAPTER field of a message by name.
-keepclassmembers class * extends com.squareup.wire.Message {
  public static com.squareup.wire.ProtoAdapter ADAPTER;
}

# RuntimeEnumAdapter calls the fromValue(int) method of an enum by name.
-keepclassmembers class * implements com.squareup.wire.WireEnum {
  public static ** fromValue(int);
}

# A WireField or WireOneofField annotation names its adapter in a string, such as "com.squareup.wire.ProtoAdapter#STRING".
# ProtoAdapter.get(String) finds that class and field by name.
# R8 does not see a read through such a string, so this rule keeps the built-in adapters and their names.
-keepnames class com.squareup.wire.ProtoAdapter
-keepclassmembers class com.squareup.wire.ProtoAdapter {
  public static com.squareup.wire.ProtoAdapter *;
}

# The reflective adapters read the values of these annotations.
# No class implements them, so without this rule R8 can replace their methods with code that throws.
-keep @interface com.squareup.wire.WireField { *; }
-keep @interface com.squareup.wire.WireOneofField { *; }
-keep @interface com.squareup.wire.WireSealedOneof { *; }
-keep @interface com.squareup.wire.WireBoxedOneof { *; }
-keep @interface com.squareup.wire.WireEnumConstant { *; }

# The reflective adapters read a field of type OneOf as a boxed oneof.
# No code creates a OneOf, so without this rule R8 can make OneOf an empty class and merge the base class of a sealed oneof into it.
# The sealed oneof field then has the type OneOf, and the reflective adapter fails on it.
-keep class com.squareup.wire.OneOf

# Wire generates these classes to keep the names of nested types when their enclosing message is pruned.
-keep @com.squareup.wire.WireEnclosingType class *
