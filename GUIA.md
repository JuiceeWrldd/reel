# Reel — guía de instalación y seguridad

## 1. Instalar en el Galaxy S22 Ultra por USB

**En el celular (solo la primera vez):**

1. Ajustes › Acerca del teléfono › Información de software.
2. Toca 7 veces seguidas **Número de compilación** hasta ver "Modo de desarrollador activado".
3. Vuelve a Ajustes › **Opciones de desarrollador** › activa **Depuración por USB**.
4. Si tienes activado **Bloqueo automático** (Ajustes › Seguridad y privacidad › Bloqueo automático), desactívalo
   temporalmente: bloquea las instalaciones por USB. Puedes reactivarlo al terminar.

**En el computador:**

5. Conecta el celular con un cable USB que transmita datos y desbloquéalo.
6. Haz doble clic en `instalar.bat` (en esta carpeta).
7. En el celular aparecerá "¿Permitir depuración por USB?" → **Permitir**.
8. Pulsa una tecla en la ventana negra para continuar. Al terminar dirá `Success`.
9. Si Play Protect pregunta, elige "Instalar de todas formas" (es tu propia app, no está en la tienda).

**Al terminar:** vuelve a Opciones de desarrollador y **desactiva Depuración por USB**. Dejarla activa es un riesgo
si alguien conecta tu celular a otro computador.

## 2. Cómo se usa

- En TikTok, X, Instagram o Facebook: **Compartir › Reel**, elige Video (MP4) o Solo audio (M4A) y toca Descargar.
  El audio se guarda en M4A tal como lo entrega la plataforma (sin convertir ni perder calidad);
  lo abre cualquier reproductor moderno.
- O copia un enlace, abre Reel y toca **Pegar**.
- Videos → Galería, álbum **Reel** (carpeta `Movies/Reel`). Audios → **Descargas/Reel**.
- **Puedes salir de la app mientras descarga** (desde la versión 1.1). Verás una notificación con el progreso
  (con botón **Cancelar**) y, al terminar, una notificación **Listo**: tócala para ver el video.
  La primera vez que descargues, Reel explica para qué son las notificaciones y Android pide el permiso.
  Si no lo das, todo funciona igual, pero sin avisos. Puedes cambiarlo en Ajustes del celular › Aplicaciones › Reel ›
  Notificaciones.
- Al terminar, el botón **Compartir** abre el menú de Android para mandar el archivo (WhatsApp, Telegram…).
- **Historial** (botón arriba): tus últimas 100 descargas con miniatura, título, sitio y fecha. Desde ahí puedes
  abrir, compartir o borrar cada una ("Borrar del celular" borra el archivo; "Solo quitar de la lista" lo deja en la
  galería). Si borras un video desde la galería, desaparece solo del historial. "Borrar todo el historial" vacía la
  lista sin tocar los archivos. El historial se guarda solo en el celular (no guarda los enlaces) y no va en copias
  de seguridad.
- **Actualizaciones del motor:** al abrir Reel, como mucho una vez cada 7 días, consulta el GitHub oficial de yt-dlp.
  Si hay versión nueva te pregunta; **nunca actualiza sin tu permiso**. Si aceptas, comprueba la huella SHA-256 con el
  archivo SHA2-256SUMS oficial de esa versión; si no coincide, no instala nada y te avisa.
  También puedes actualizar cuando quieras: Ajustes › **Actualizar motor** (útil si un sitio deja de funcionar).

## 3. Riesgos de la sesión de Instagram y cómo protegerla

**Riesgos reales:**

- Las cookies de sesión **equivalen a tu contraseña**: quien las obtenga entra a tu cuenta sin clave ni código.
- Instagram prohíbe las descargas automatizadas. Puede pedirte verificaciones, cerrar la sesión o, en casos
  raros, restringir o suspender la cuenta.
- Si el celular tiene malware con acceso root, o alguien con tu PIN y el celular en la mano, ninguna app puede
  proteger del todo esos datos.

**Qué hace Reel:**

- Carga la página real de Instagram; **nunca ve ni guarda tu contraseña**.
- Solo permite navegar por instagram.com / facebook.com, muestra el dominio arriba y bloquea capturas de pantalla.
- Cifra las cookies con AES-256; la llave vive en el chip seguro del celular (Android Keystore) y no se puede copiar.
- Borra los datos del navegador interno al terminar. Nada se incluye en copias de seguridad.
- Las cookies solo se usan con enlaces de Instagram. Durante una descarga se descifran unos segundos a un archivo
  temporal privado que se sobrescribe y borra al terminar.
- "Cerrar sesión y borrar cookies" elimina el archivo y destruye la llave.

**Recomendaciones:**

1. **Usa una cuenta secundaria**, no tu cuenta principal. Es la protección más efectiva.
2. Inicia sesión solo si hace falta: muchos Reels públicos se descargan sin sesión.
3. Activa la **verificación en dos pasos** en Instagram.
4. No descargues decenas de videos seguidos.
5. Antes de escribir tu contraseña, comprueba que arriba diga `https://www.instagram.com` en verde.
6. Si pierdes el celular: desde otro dispositivo, Instagram › Centro de cuentas › Contraseña y seguridad ›
   Dónde iniciaste sesión › cierra esa sesión, y cambia la contraseña.
7. Mantén el celular con PIN/huella y actualizado.

## 4. Tu clave de firma

La clave identifica la app como tuya. Android solo acepta actualizar Reel si la nueva versión está firmada con
**la misma clave**. Si la pierdes, tendrás que desinstalar y reinstalar (perdiendo la sesión guardada). Si alguien
la roba, podría crear una "actualización" falsa de tu app.

- Clave: `firma\reel-firma.jks`
- Contraseña: dentro de `keystore.properties` (línea `storePassword`)
- Huella SHA-256 del certificado: `5D:BF:77:89:D1:9F:73:5F:8B:FF:53:56:AF:F8:19:12:54:D0:87:F8:9F:5B:8B:4C:DC:EE:FA:5D:6F:72:52:AF`

**Cómo guardarla:**

1. Copia `firma\reel-firma.jks` a una memoria USB (o disco externo) que guardes en casa.
2. Guarda la contraseña en un gestor de contraseñas (Bitwarden, 1Password, Samsung Pass…), **separada** del archivo.
3. No las envíes por correo ni WhatsApp, ni las subas a GitHub o a una nube sin cifrar.
   (El archivo `.gitignore` ya impide subirlas por accidente si algún día usas git.)

## 5. Qué garantiza el proyecto

- Permisos (todos los que pide Reel):
  - **Internet:** descargar directo de cada plataforma.
  - **Notificaciones:** progreso y aviso de "Listo". Se pide solo al descargar por primera vez y puedes negarlo.
  - **Servicio en primer plano (sincronización de datos):** seguir descargando aunque salgas de la app. Android
    obliga a mostrar la notificación mientras está activo; se apaga solo al terminar.

  Ninguno da acceso a tus fotos, contactos, ubicación, cámara ni micrófono. (El "DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
  que aparece en algunas herramientas es interno de Android y no da acceso a nada tuyo.)
- Las notificaciones solo muestran el nombre del archivo, nunca el enlace ni datos de tu cuenta.
- Sin anuncios, analíticas ni rastreadores. Sin servidores intermedios: el celular habla directo con cada plataforma.
- Dependencias solo de Google y Maven Central, con versiones fijas y huellas SHA-256 registradas en
  `gradle\verification-metadata.xml` (si un archivo cambiara, la compilación falla).
- yt-dlp se actualiza solo desde `github.com/yt-dlp/yt-dlp`, verificando la huella SHA-256 antes de instalar.
  Nota: esa huella protege contra archivos corruptos o manipulados en el camino; no protegería si el propio
  repositorio oficial de yt-dlp fuera comprometido.

## 6. Volver a compilar

Doble clic en `compilar.bat`. Genera de nuevo `Reel.apk`. Luego `instalar.bat`.
