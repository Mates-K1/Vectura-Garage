# Glance looks placed widgets up by the GlanceAppWidget subclass name
# (GlanceAppWidgetManager.getGlanceIds, updateAll). R8 class merging folded the four widget
# classes into one, so a refresh drew the maintenance widget into every widget (issue #136).
# Keeping each subclass keeps them distinct.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget
