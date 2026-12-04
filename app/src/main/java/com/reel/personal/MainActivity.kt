package com.reel.personal

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    /** Enlace recibido desde el menú "Compartir" de otra app. */
    private val compartido = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            recibir(intent)
            Motor.revisarSiToca() // ¿versión nueva del motor? (como mucho una vez cada 7 días)
        }
        setContent { TemaReel { Aplicacion(compartido) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recibir(intent)
    }

    private fun recibir(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND && i.type == "text/plain") {
            val enlace = extraerEnlace(i.getStringExtra(Intent.EXTRA_TEXT))
            if (enlace != null) compartido.value = enlace
            else Toast.makeText(this, "Lo compartido no contiene ningún enlace.", Toast.LENGTH_LONG).show()
        }
    }
}

/** true solo la primera vez: Android 13+, permiso no concedido y nunca se preguntó. */
fun debePedirNotificaciones(c: Context): Boolean =
    Build.VERSION.SDK_INT >= 33 && !Avisos.permitidas(c) &&
        !c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getBoolean("notificaciones_preguntadas", false)

fun marcarNotificacionesPreguntadas(c: Context) {
    c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putBoolean("notificaciones_preguntadas", true).apply()
}

/** Saca el primer enlace web de un texto (las apps suelen compartir "mira esto https://…"). */
fun extraerEnlace(texto: String?): String? {
    val hallado = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE).find(texto ?: "") ?: return null
    val limpio = hallado.value.trimEnd('.', ',', ')', ']', '!', '?')
    // Siempre conexión cifrada.
    return if (limpio.startsWith("http://", ignoreCase = true)) "https://" + limpio.substring(7) else limpio
}

@Composable
private fun Aplicacion(compartido: MutableState<String?>) {
    val contexto = LocalContext.current
    val prefs = remember { contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE) }
    var pantalla by rememberSaveable { mutableStateOf("inicio") }
    var enlace by rememberSaveable { mutableStateOf("") }
    var formato by rememberSaveable {
        // "MP3" es el valor que guardaban versiones anteriores de Reel.
        mutableStateOf(if (prefs.getString("formato", "MP4") in setOf("AUDIO", "MP3")) Formato.AUDIO else Formato.MP4)
    }

    LaunchedEffect(compartido.value) {
        compartido.value?.let {
            enlace = it
            pantalla = "inicio"
            Motor.volverAReposo()
            compartido.value = null
        }
    }
    BackHandler(pantalla != "inicio") { pantalla = "inicio" }
    AvisoActualizacion()

    Column(
        Modifier
            .fillMaxSize()
            .background(Paleta.Fondo)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (pantalla == "inicio") {
            PantallaInicio(
                enlace = enlace,
                alCambiarEnlace = { enlace = it },
                formato = formato,
                alCambiarFormato = {
                    formato = it
                    prefs.edit().putString("formato", it.name).apply()
                },
                abrirAjustes = { pantalla = "ajustes" },
                abrirHistorial = { pantalla = "historial" },
            )
        } else if (pantalla == "historial") {
            PantallaHistorial(volver = { pantalla = "inicio" })
        } else {
            PantallaAjustes(volver = { pantalla = "inicio" })
        }
    }
}

// ───────────────────────────── Inicio ─────────────────────────────

@Composable
private fun PantallaInicio(
    enlace: String,
    alCambiarEnlace: (String) -> Unit,
    formato: Formato,
    alCambiarFormato: (Formato) -> Unit,
    abrirAjustes: () -> Unit,
    abrirHistorial: () -> Unit,
) {
    val contexto = LocalContext.current
    val motor by Motor.estado.collectAsState()
    val descarga by Motor.descarga.collectAsState()
    val enCurso = descarga is EstadoDescarga.EnCurso

    // Primera descarga: se explica para qué sirven las notificaciones antes de pedir el permiso.
    // Diga lo que diga, la descarga empieza igual.
    var pendiente by remember { mutableStateOf<Pair<String, Formato>?>(null) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendiente?.let { (url, f) -> Motor.descargar(url, f) }
        pendiente = null
    }
    pendiente?.let { (url, f) ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = Paleta.Tarjeta,
            title = { Text("Notificaciones") },
            text = {
                Text(
                    "Reel puede seguir descargando aunque salgas de la app. Para eso Android muestra una " +
                        "notificación con el progreso, y otra cuando el video esté listo (tócala para verlo).\n\n" +
                        "Solo se usan para eso. Si no las permites, todo funciona igual, pero no verás el aviso.",
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    marcarNotificacionesPreguntadas(contexto)
                    pedirPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Continuar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    marcarNotificacionesPreguntadas(contexto)
                    pendiente = null
                    Motor.descargar(url, f)
                }) { Text("Ahora no", color = Paleta.Tenue) }
            },
        )
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Reel",
            style = TextStyle(brush = Paleta.Degradado, fontSize = 40.sp, fontWeight = FontWeight.Black),
            modifier = Modifier.weight(1f),
        )
        BotonSecundario("Historial", alPulsar = abrirHistorial)
        Spacer(Modifier.width(8.dp))
        BotonSecundario("Ajustes", alPulsar = abrirAjustes)
    }
    Text("Guarda videos de TikTok, X, Instagram, Facebook y más.", color = Paleta.Tenue, fontSize = 15.sp)

    Tarjeta {
        Text("Enlace", color = Paleta.Tenue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = enlace,
            onValueChange = alCambiarEnlace,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("https://…", color = Paleta.Tenue) },
            enabled = !enCurso,
            maxLines = 3,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonSecundario("Pegar", Modifier.weight(1f), activo = !enCurso) {
                val portapapeles = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val texto = portapapeles.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(contexto)?.toString()
                val hallado = extraerEnlace(texto)
                if (hallado != null) {
                    alCambiarEnlace(hallado)
                    Motor.volverAReposo()
                } else {
                    Toast.makeText(contexto, "No hay ningún enlace copiado.", Toast.LENGTH_SHORT).show()
                }
            }
            BotonSecundario("Borrar", Modifier.weight(1f), color = Paleta.Tenue, activo = !enCurso && enlace.isNotEmpty()) {
                alCambiarEnlace("")
                Motor.volverAReposo()
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OpcionFormato("Video", "MP4 · compatible con todo", formato == Formato.MP4, !enCurso, Modifier.weight(1f)) {
            alCambiarFormato(Formato.MP4)
        }
        OpcionFormato("Solo audio", "Audio (M4A)", formato == Formato.AUDIO, !enCurso, Modifier.weight(1f)) {
            alCambiarFormato(Formato.AUDIO)
        }
    }

    when (val m = motor) {
        EstadoMotor.Preparando -> Tarjeta {
            Text("Preparando el motor de descarga…", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("La primera vez tarda unos segundos.", color = Paleta.Tenue, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Paleta.Rosa, trackColor = Paleta.Borde)
        }
        is EstadoMotor.Roto -> Tarjeta {
            Text("El motor no pudo iniciarse", color = Paleta.Rojo, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(m.detalle, color = Paleta.Tenue, fontSize = 13.sp)
        }
        EstadoMotor.Listo -> {
            val enlaceValido = extraerEnlace(enlace.trim()) != null
            if (!enCurso) {
                BotonPrincipal("Descargar", activo = enlaceValido) {
                    val url = extraerEnlace(enlace.trim())!!
                    if (debePedirNotificaciones(contexto)) pendiente = url to formato
                    else Motor.descargar(url, formato)
                }
            }
        }
    }

    when (val d = descarga) {
        EstadoDescarga.Reposo -> Unit
        is EstadoDescarga.EnCurso -> Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.etapa, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (d.porcentaje >= 0f) {
                    Text("${d.porcentaje.toInt()} %", color = Paleta.Naranja, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            if (d.porcentaje >= 0f) {
                LinearProgressIndicator(
                    progress = { (d.porcentaje / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = Paleta.Rosa,
                    trackColor = Paleta.Borde,
                )
            } else {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = Paleta.Rosa,
                    trackColor = Paleta.Borde,
                )
            }
            Spacer(Modifier.height(14.dp))
            BotonSecundario("Cancelar", Modifier.fillMaxWidth(), color = Paleta.Rojo) { Motor.cancelar() }
        }
        is EstadoDescarga.Terminada -> Tarjeta {
            Text("¡Listo!", color = Paleta.Verde, fontWeight = FontWeight.Black, fontSize = 22.sp)
            Spacer(Modifier.height(4.dp))
            val hayVideo = d.archivos.any { it.mime.startsWith("video/") }
            Text(
                if (hayVideo) "Guardado en la Galería, álbum «Reel» (carpeta Movies/Reel)."
                else "Guardado en Descargas, carpeta «Reel».",
                color = Paleta.Tenue, fontSize = 14.sp,
            )
            d.aviso?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = Paleta.Naranja, fontSize = 14.sp)
            }
            d.archivos.forEach { a ->
                Spacer(Modifier.height(12.dp))
                Text(a.nombre, fontSize = 14.sp, maxLines = 2)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotonSecundario("Abrir", Modifier.weight(1f)) {
                        if (!abrirArchivo(contexto, a.uri, a.mime))
                            Toast.makeText(contexto, "No hay ninguna app para abrir este archivo.", Toast.LENGTH_SHORT).show()
                    }
                    // Menú Compartir de Android: WhatsApp, Telegram, correo…
                    BotonSecundario("Compartir", Modifier.weight(1f)) {
                        compartirArchivo(contexto, a.uri, a.mime)
                    }
                }
            }
        }
        is EstadoDescarga.Fallida -> Tarjeta {
            var verDetalle by remember(d) { mutableStateOf(false) }
            Text("No se pudo descargar", color = Paleta.Rojo, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text(d.mensaje, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { verDetalle = !verDetalle }) {
                Text(if (verDetalle) "Ocultar detalle técnico" else "Ver detalle técnico", color = Paleta.Tenue)
            }
            if (verDetalle) Text(d.detalle, color = Paleta.Tenue, fontSize = 12.sp)
        }
    }

    Text(
        "Consejo: en TikTok, X o Instagram toca Compartir y elige Reel.",
        color = Paleta.Tenue, fontSize = 13.sp,
    )
}

@Composable
private fun OpcionFormato(
    titulo: String,
    subtitulo: String,
    elegido: Boolean,
    activo: Boolean,
    modifier: Modifier,
    alPulsar: () -> Unit,
) {
    val forma = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(forma)
            .background(if (elegido) Paleta.Rosa.copy(alpha = 0.14f) else Paleta.Tarjeta)
            .border(if (elegido) 2.dp else 1.dp, if (elegido) Paleta.Rosa else Paleta.Borde, forma)
            .clickable(enabled = activo, onClick = alPulsar)
            .padding(16.dp)
    ) {
        Text(titulo, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (elegido) Color.White else Paleta.Texto)
        Spacer(Modifier.height(2.dp))
        Text(subtitulo, color = Paleta.Tenue, fontSize = 12.sp)
    }
}

// ───────────────────────────── Acerca de ─────────────────────────────

/** Nombre, versión, autoría, licencia y agradecimientos. Los enlaces se abren en el navegador del celular. */
@Composable
private fun AcercaDe() {
    val contexto = LocalContext.current
    val version = remember {
        try {
            contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName
        } catch (e: Exception) {
            null
        }
    }
    Tarjeta {
        Text("Acerca de", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text("Reel" + (version?.let { " · versión $it" } ?: ""), fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Enlace("Hecho por ", "JuiceeWrldd", "https://github.com/JuiceeWrldd")
        Enlace("Licencia ", "GPL-3.0 · ver el código", "https://github.com/JuiceeWrldd/reel")
        Spacer(Modifier.height(10.dp))
        Text("Agradecimientos", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(
            "Reel funciona gracias a dos proyectos de código abierto:",
            color = Paleta.Tenue, fontSize = 13.sp,
        )
        Enlace("•  ", "yt-dlp", "https://github.com/yt-dlp/yt-dlp", " — el motor de descarga")
        Enlace("•  ", "youtubedl-android", "https://github.com/JunkFood02/youtubedl-android", " — lo hace funcionar en Android")
    }
}

/** Una línea con una parte tocable (en rosa) que abre [url] en el navegador. */
@Composable
private fun Enlace(antes: String, texto: String, url: String, despues: String = "") {
    val contexto = LocalContext.current
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            append(antes)
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Paleta.Rosa, fontWeight = FontWeight.SemiBold))
            append(texto)
            pop()
            append(despues)
        },
        color = Paleta.Tenue,
        fontSize = 14.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                try {
                    contexto.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                } catch (e: Exception) {
                    Toast.makeText(contexto, "No hay un navegador para abrir el enlace.", Toast.LENGTH_SHORT).show()
                }
            }
            .padding(vertical = 6.dp),
    )
}

// ───────────────────────────── Ajustes ─────────────────────────────

@Composable
private fun PantallaAjustes(volver: () -> Unit) {
    val contexto = LocalContext.current
    val motor by Motor.estado.collectAsState()
    val version by Motor.version.collectAsState()
    val actualizacion by Motor.actualizacion.collectAsState()

    var refresco by remember { mutableIntStateOf(0) }
    val haySesion = remember(refresco) { Boveda.existe(contexto) }
    val fechaSesion = remember(refresco) { Boveda.fecha(contexto) }
    var avisoRiesgos by remember { mutableStateOf(false) }
    var confirmarCierre by remember { mutableStateOf(false) }
    val lanzadorLogin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresco++
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BotonSecundario("‹ Volver", alPulsar = volver)
        Spacer(Modifier.width(14.dp))
        Text("Ajustes", fontSize = 26.sp, fontWeight = FontWeight.Black)
    }

    Tarjeta {
        Text("Sesión de Instagram", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        if (haySesion) {
            Text("● Sesión iniciada", color = Paleta.Verde, fontWeight = FontWeight.SemiBold)
            Text(
                "Guardada el " + DateFormat.getDateInstance(DateFormat.LONG).format(Date(fechaSesion)) +
                    ". Cifrada, solo en este celular.",
                color = Paleta.Tenue, fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            BotonSecundario("Cerrar sesión y borrar cookies", Modifier.fillMaxWidth(), color = Paleta.Rojo) {
                confirmarCierre = true
            }
        } else {
            Text("○ Sin sesión", color = Paleta.Tenue, fontWeight = FontWeight.SemiBold)
            Text(
                "Muchos Reels públicos se descargan sin sesión. Inicia sesión solo si Instagram lo exige.",
                color = Paleta.Tenue, fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            BotonSecundario("Iniciar sesión en Instagram", Modifier.fillMaxWidth()) { avisoRiesgos = true }
        }
    }

    Tarjeta {
        Text("Motor de descarga", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            when (motor) {
                EstadoMotor.Preparando -> "Preparando…"
                is EstadoMotor.Roto -> "No disponible"
                EstadoMotor.Listo -> "yt-dlp " + (version ?: "…")
            },
            color = Paleta.Tenue,
        )
        Spacer(Modifier.height(12.dp))
        val trabajando = actualizacion is EstadoActualizacion.Trabajando
        BotonSecundario(
            if (trabajando) "Actualizando…" else "Actualizar motor",
            Modifier.fillMaxWidth(),
            activo = !trabajando && motor == EstadoMotor.Listo,
        ) { Motor.actualizar() }
        when (val a = actualizacion) {
            is EstadoActualizacion.Hecho -> {
                Spacer(Modifier.height(10.dp)); Text(a.mensaje, color = Paleta.Verde, fontSize = 14.sp)
            }
            is EstadoActualizacion.Error -> {
                Spacer(Modifier.height(10.dp)); Text(a.mensaje, color = Paleta.Rojo, fontSize = 14.sp)
            }
            EstadoActualizacion.Trabajando -> {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Paleta.Rosa, trackColor = Paleta.Borde)
            }
            EstadoActualizacion.Reposo -> Unit
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Se descarga solo del repositorio oficial github.com/yt-dlp/yt-dlp y se verifica su huella SHA-256 antes de instalarlo. Actualízalo cuando un sitio deje de funcionar.",
            color = Paleta.Tenue, fontSize = 12.sp,
        )
    }

    Tarjeta {
        Text("Privacidad", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        listOf(
            "Tu celular descarga directo de cada plataforma. No hay servidores intermedios.",
            "Sin anuncios, sin analíticas, sin rastreadores.",
            "Permisos: Internet, notificaciones y servicio en primer plano. Nada más.",
            "Las cookies de Instagram nunca salen del celular y solo se usan con enlaces de Instagram.",
        ).forEach {
            Text("•  $it", color = Paleta.Tenue, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp))
        }
    }

    AcercaDe()

    if (avisoRiesgos) {
        AlertDialog(
            onDismissRequest = { avisoRiesgos = false },
            containerColor = Paleta.Tarjeta,
            title = { Text("Antes de iniciar sesión") },
            text = {
                Text(
                    "• Las cookies de sesión equivalen a tu contraseña: quien las tenga entra a tu cuenta. Reel las guarda cifradas y solo en este celular.\n\n" +
                        "• Instagram no permite descargas automáticas. Puede pedirte verificaciones, cerrar la sesión o, en casos raros, restringir la cuenta.\n\n" +
                        "• Recomendado: usa una cuenta secundaria, activa la verificación en dos pasos y no descargues muchos videos seguidos.\n\n" +
                        "• Comprueba que arriba diga instagram.com antes de escribir tu contraseña.",
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    avisoRiesgos = false
                    lanzadorLogin.launch(Intent(contexto, InstagramLoginActivity::class.java))
                }) { Text("Entendido, continuar") }
            },
            dismissButton = { TextButton(onClick = { avisoRiesgos = false }) { Text("Cancelar", color = Paleta.Tenue) } },
        )
    }

    if (confirmarCierre) {
        AlertDialog(
            onDismissRequest = { confirmarCierre = false },
            containerColor = Paleta.Tarjeta,
            title = { Text("¿Cerrar sesión?") },
            text = {
                Text(
                    "Se borrarán las cookies y la llave de cifrado de este celular. Para invalidar la sesión también en Instagram, ciérrala desde Instagram › Centro de cuentas › Contraseña y seguridad › Dónde iniciaste sesión.",
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Boveda.borrar(contexto)
                    confirmarCierre = false
                    refresco++
                    Toast.makeText(contexto, "Sesión cerrada y cookies borradas.", Toast.LENGTH_SHORT).show()
                }) { Text("Borrar", color = Paleta.Rojo) }
            },
            dismissButton = { TextButton(onClick = { confirmarCierre = false }) { Text("Cancelar", color = Paleta.Tenue) } },
        )
    }
}

// ──────────────────────── Aviso de versión nueva ────────────────────────

/**
 * Pregunta si quieres actualizar el motor cuando hay versión nueva. Nunca actualiza solo.
 * Si aceptas, muestra el progreso y el resultado (incluido el aviso si la huella SHA-256 no coincide).
 */
@Composable
private fun AvisoActualizacion() {
    val nueva by Motor.nuevaVersion.collectAsState()
    val instalada by Motor.version.collectAsState()
    val actualizacion by Motor.actualizacion.collectAsState()
    var mostrarResultado by remember { mutableStateOf(false) }

    nueva?.let { v ->
        AlertDialog(
            onDismissRequest = { Motor.descartarAviso() },
            containerColor = Paleta.Tarjeta,
            title = { Text("Hay una versión nueva del motor") },
            text = {
                Text(
                    "yt-dlp $v está disponible" + (instalada?.let { " (tienes la $it)" } ?: "") + ".\n\n" +
                        "Las versiones nuevas arreglan descargas cuando TikTok, Instagram u otros sitios cambian algo. " +
                        "Se descarga solo del GitHub oficial de yt-dlp y se comprueba su huella SHA-256 antes de instalarla.",
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Motor.descartarAviso()
                    mostrarResultado = true
                    Motor.actualizar()
                }) { Text("Actualizar") }
            },
            dismissButton = {
                TextButton(onClick = { Motor.descartarAviso() }) { Text("Ahora no", color = Paleta.Tenue) }
            },
        )
    }

    if (mostrarResultado) {
        val trabajando = actualizacion is EstadoActualizacion.Trabajando
        AlertDialog(
            onDismissRequest = { if (!trabajando) mostrarResultado = false },
            containerColor = Paleta.Tarjeta,
            title = { Text(if (trabajando) "Actualizando el motor…" else "Actualización del motor") },
            text = {
                Column {
                    when (val a = actualizacion) {
                        EstadoActualizacion.Trabajando, EstadoActualizacion.Reposo -> {
                            Text("Descargando y verificando la huella…", fontSize = 14.sp)
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Paleta.Rosa, trackColor = Paleta.Borde)
                        }
                        is EstadoActualizacion.Hecho -> Text(a.mensaje, color = Paleta.Verde, fontSize = 14.sp)
                        is EstadoActualizacion.Error -> Text(a.mensaje, color = Paleta.Rojo, fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                if (!trabajando) TextButton(onClick = { mostrarResultado = false }) { Text("Cerrar") }
            },
        )
    }
}
