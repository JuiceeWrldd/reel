# Reel

**Descargador de videos para Android: privado, liviano y sin servidores intermedios.**

Reel descarga videos y audio de TikTok, X (Twitter), Instagram, Facebook y cientos de sitios más **directamente en el celular**. No hay servidores intermedios, anuncios, rastreadores ni cuentas: el teléfono habla directo con la plataforma del video.

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Versión](https://img.shields.io/badge/versión-1.1-FF3D71)
![Licencia](https://img.shields.io/badge/licencia-GPL--3.0-blue)
![APK](https://img.shields.io/badge/APK-~20%20MB-informational)

---

## ✨ Funciones

- **Menú Compartir de Android:** en TikTok, X, Instagram o Facebook tocas *Compartir › Reel* y listo. También puedes pegar el enlace a mano.
- **Video MP4 o solo audio (M4A)**, compatibles con cualquier celular y con WhatsApp. El audio se guarda tal como lo entrega la plataforma, sin recodificar.
- **Descargas en segundo plano:** puedes salir de la app. Una notificación muestra el progreso (con botón *Cancelar*) y otra avisa cuando termina; al tocarla se abre el video.
- **Compartir al terminar**, directo a WhatsApp, Telegram, correo, etc.
- **Historial** de las últimas 100 descargas, con miniatura, título, sitio y fecha. Desde ahí puedes abrir, compartir o borrar cada archivo. Si borras un video desde la galería, el historial lo detecta y lo quita.
- **Reels de Instagram con sesión**, mediante un inicio de sesión integrado y cookies cifradas que nunca salen del celular.
- **Motor actualizable:** como mucho una vez por semana, al abrir la app, revisa si hay una versión nueva de yt-dlp y **pregunta antes de instalarla**.
- **Diseño propio** oscuro, en español, con una sección *Acerca de* en Ajustes.

## 📱 Cómo se usa

1. En la app del video toca **Compartir › Reel** (o copia el enlace, abre Reel y toca **Pegar**).
2. Elige **Video (MP4)** o **Solo audio (M4A)** y toca **Descargar**.
3. Los videos quedan en la Galería, álbum **Reel** (`Movies/Reel`). Los audios, en **Descargas/Reel**.

Si un sitio deja de funcionar, ve a **Ajustes › Actualizar motor**.

## 🔒 Seguridad y privacidad por diseño

| Decisión | Cómo se implementó |
|---|---|
| Sin servidores de terceros | yt-dlp corre **dentro del celular**. Aparte de las plataformas de video, la única conexión es al GitHub oficial de yt-dlp, para buscar actualizaciones. |
| Actualizaciones verificadas | Cada versión nueva del motor se compara con su huella **SHA-256** oficial (`SHA2-256SUMS`). Si no coincide, no se instala. Nunca se actualiza sin permiso. |
| Sesión de Instagram protegida | Las cookies se cifran con **AES-256-GCM** y la llave vive en el **Android Keystore** (en el chip StrongBox cuando el equipo lo tiene). La app nunca ve la contraseña, y un botón cierra la sesión y destruye la llave. |
| Pantalla de inicio de sesión blindada | Solo navega por dominios de Instagram y Facebook, muestra el dominio y **bloquea capturas de pantalla** (`FLAG_SECURE`). |
| Permisos mínimos | Solo Internet, notificaciones y servicio en primer plano. **No** pide almacenamiento, cámara, contactos ni ubicación: los archivos se guardan con `MediaStore`. |
| Sin copias de seguridad de datos sensibles | `allowBackup="false"` y reglas de extracción de datos que excluyen toda la app (cookies, historial, ajustes). |
| Solo conexiones cifradas | `network_security_config` prohíbe el tráfico sin HTTPS y solo confía en los certificados del sistema. |
| Cadena de compilación verificada | Repositorios solo de Google y Maven Central, versiones fijas y **verificación de dependencias de Gradle** (`verification-metadata.xml`), que valida cada librería por su huella SHA-256. El yt-dlp incluido se descarga del GitHub oficial con versión fija y huella comprobada. |
| Sin analíticas ni anuncios | Cero SDKs de rastreo. Solo librerías oficiales de AndroidX y el motor de descarga. |

En [`GUIA.md`](GUIA.md) se explican los riesgos de usar la sesión de Instagram y cómo protegerla.

## 🪶 Optimización

| | Antes | Después |
|---|---|---|
| Tamaño del APK | 80,5 MB | **20,7 MB** |
| Espacio total instalado | 297 MB | **88 MB** |

- **Sin FFmpeg.** Cuando la plataforma entrega video y audio por separado, se unen con `MediaMuxer`, que ya viene en Android. No se recodifica, así que no se pierde calidad.
- **R8** con reducción de código y recursos, y reglas ProGuard específicas para el motor.
- **Compilado solo para `arm64-v8a`**, la arquitectura de los celulares modernos.
- Al iniciar se borran los restos de versiones anteriores del motor.

## 🧱 Tecnologías

- **Kotlin** + **Jetpack Compose** (Material 3)
- [**youtubedl-android**](https://github.com/JunkFood02/youtubedl-android): Python y [**yt-dlp**](https://github.com/yt-dlp/yt-dlp) dentro de Android
- APIs de Android: `MediaStore`, `MediaMuxer` / `MediaExtractor`, Android Keystore, servicios en primer plano y notificaciones
- Gradle (Kotlin DSL) con verificación de dependencias

### Estructura del código

```
app/src/main/java/com/reel/personal/
├── MainActivity.kt            Pantallas de inicio y ajustes (Compose) y recepción de enlaces compartidos
├── ReelApp.kt                 Arranque de la app
├── Motor.kt                   Ejecuta yt-dlp, elige formatos y procesa el resultado
├── Medios.kt                  Une video y audio con MediaMuxer (sin FFmpeg)
├── DescargaServicio.kt        Servicio en primer plano para descargar en segundo plano
├── Avisos.kt                  Notificaciones de progreso y "Listo"
├── Historial.kt               Historial local (JSON privado), abrir y compartir
├── PantallaHistorial.kt       Pantalla del historial
├── Galeria.kt                 Guardado en Galería/Descargas mediante MediaStore
├── Actualizador.kt            Actualización del motor verificada con SHA-256
├── Boveda.kt                  Cifrado AES-GCM de la sesión con Android Keystore
├── InstagramLoginActivity.kt  Inicio de sesión integrado y restringido
└── Tema.kt                    Colores y estilo propios
```

## 🛠️ Compilar

Requisitos: Android Studio (trae su propio Java) y un celular con Android 10 o superior y la depuración USB activada.

1. Clona el repositorio y ábrelo en Android Studio (*File › Open*).
2. Si Android Studio no está en `C:/Program Files/Android/Android Studio`, cambia la línea `org.gradle.java.home` de `gradle.properties` (o bórrala en macOS/Linux).
3. Crea tu propia clave de firma y un archivo `keystore.properties` en la raíz:
   ```properties
   storeFile=firma/mi-firma.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
   Estos archivos **no** se suben al repositorio: están en `.gitignore`, igual que los APK.
4. Elige la variante **release** (*Build › Select Build Variant*) y pulsa **Run ▶**.

En Windows también puedes hacer doble clic en `compilar.bat` (genera `Reel.apk`) y luego en `instalar.bat` (lo instala por USB). La guía paso a paso de instalación, de la sesión de Instagram y de cómo guardar la clave de firma está en [`GUIA.md`](GUIA.md).

## ⚖️ Aviso legal

Reel es un proyecto personal y educativo. Úsalo solo para guardar contenido que tengas derecho a descargar, y respeta los derechos de autor y los términos de servicio de cada plataforma. Reel **no está afiliado** a TikTok, X, Meta (Instagram/Facebook) ni Google (YouTube); sus marcas pertenecen a sus respectivos dueños.

## 📄 Licencia

[GNU GPL v3.0](LICENSE). Reel usa `youtubedl-android`, que se distribuye bajo GPL-3.0, por eso este proyecto usa la misma licencia.

**Agradecimientos:** a [yt-dlp](https://github.com/yt-dlp/yt-dlp) y sus colaboradores, y a [youtubedl-android](https://github.com/JunkFood02/youtubedl-android), que hacen posible llevar yt-dlp a Android.

---

## 💜 Hecho por JuiceeWrldd

Diseñado y desarrollado por **[JuiceeWrldd](https://github.com/JuiceeWrldd)**: idea, requisitos, decisiones de seguridad y pruebas. El código se desarrolló con apoyo de **Claude Code** (asistente de programación con IA).

Si te interesa el proyecto, visita mi perfil de GitHub para ver mis otros proyectos.
