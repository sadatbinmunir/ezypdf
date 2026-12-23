# Keep PdfBox resource loader and core classes intact
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**

# Keep Room schema entities & DAOs
-keep class com.perfectpdf.app.core.data.db.** { *; }
