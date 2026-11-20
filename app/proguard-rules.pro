# Reglas de R8 para Reel.
# R8 borra y renombra el código que cree que no se usa. Lo que se usa "por nombre"
# (reflexión) hay que protegerlo aquí; si no, la app compila pero falla al usarla.

# ── youtubedl-android ──────────────────────────────────────────────
# Motor de descarga. Sus modelos (VideoInfo, VideoFormat…) los rellena Jackson
# por reflexión, y su API se llama desde Reel. Es poco código: se conserva entero.
-keep class com.yausername.** { *; }

# ── Apache Commons Compress (descomprime Python la primera vez) ────
# Crea por reflexión los "campos extra" de ZIP con su constructor vacío.
# Sin esta regla, la app se cierra al abrirse por primera vez tras instalarla.
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { <init>(); }

# ── Jackson (lector de JSON que usa el motor) ──────────────────────
# Necesita las anotaciones y los tipos genéricos para mapear JSON a clases.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.JsonCreator *;
    @com.fasterxml.jackson.annotation.JsonProperty *;
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties *;
}
# Carga por nombre sus serializadores opcionales (DOM, java.sql…).
-keep class com.fasterxml.jackson.databind.ext.** { *; }
# Jackson menciona clases de Java de escritorio que Android no tiene (java.beans…).
# No se usan en Android: solo se silencia el aviso.
-dontwarn com.fasterxml.jackson.databind.ext.**
-dontwarn java.beans.**
