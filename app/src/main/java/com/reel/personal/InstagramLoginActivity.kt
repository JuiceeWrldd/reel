package com.reel.personal

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Inicio de sesión de Instagram dentro de la app.
 *
 * - Carga la página REAL de Instagram; la app nunca ve ni guarda tu contraseña.
 * - Solo permite navegar por instagram.com y facebook.com (por si entras con Facebook).
 * - Arriba se muestra siempre el dominio que estás viendo.
 * - Bloquea capturas de pantalla mientras está abierta.
 * - Al detectar la sesión: cifra las cookies en la Bóveda y borra todo rastro del navegador.
 */
class InstagramLoginActivity : ComponentActivity() {
    private var web: WebView? = null
    private var terminado = false
    private var dominio by mutableStateOf("www.instagram.com")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        limpiarNavegador()

        setContent {
            TemaReel {
                BackHandler {
                    val w = web
                    if (w != null && w.canGoBack()) w.goBack() else finish()
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(Paleta.Fondo)
                        .systemBarsPadding()
                        .imePadding()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Estás en", color = Paleta.Tenue, fontSize = 12.sp)
                            Text(
                                "https://$dominio",
                                color = if (esDominioInstagram(dominio)) Paleta.Verde else Paleta.Naranja,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            )
                        }
                        BotonSecundario("Cancelar") { finish() }
                    }
                    AndroidView(
                        factory = { crearNavegador() },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun crearNavegador(): WebView {
        val w = WebView(this)
        web = w
        w.settings.apply {
            javaScriptEnabled = true          // Instagram no funciona sin JavaScript
            domStorageEnabled = true
            allowFileAccess = false           // el navegador no puede leer archivos del celular
            allowContentAccess = false
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false)

        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                val permitido = u.scheme == "https" && esDominioPermitido(u.host.orEmpty())
                if (!permitido && request.isForMainFrame) {
                    Toast.makeText(
                        this@InstagramLoginActivity,
                        "Bloqueado: aquí solo se puede abrir Instagram.",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                return !permitido
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                actualizarDominio(url)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                actualizarDominio(url)
                revisarSesion()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                actualizarDominio(url)
                revisarSesion()
            }
        }
        w.loadUrl("https://www.instagram.com/accounts/login/")
        return w
    }

    private fun actualizarDominio(url: String?) {
        val h = try { android.net.Uri.parse(url).host } catch (e: Exception) { null }
        if (!h.isNullOrBlank()) dominio = h
    }

    /** Si Instagram ya entregó la cookie de sesión, guardarla cifrada y salir. */
    private fun revisarSesion() {
        if (terminado) return
        val crudas = CookieManager.getInstance().getCookie("https://www.instagram.com") ?: return
        val pares = crudas.split(";").mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i).trim() to it.substring(i + 1).trim()
        }
        if (pares.none { it.first == "sessionid" && it.second.isNotBlank() }) return
        terminado = true

        // Formato de cookies "Netscape", el que entiende yt-dlp.
        val caduca = System.currentTimeMillis() / 1000 + 365L * 24 * 3600
        val texto = buildString {
            append("# Netscape HTTP Cookie File\n")
            for ((nombre, valor) in pares) {
                append(".instagram.com\tTRUE\t/\tTRUE\t$caduca\t$nombre\t$valor\n")
            }
        }
        try {
            Boveda.guardar(this, texto)
            Toast.makeText(this, "Sesión guardada y cifrada en este celular.", Toast.LENGTH_LONG).show()
            setResult(RESULT_OK)
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo cifrar la sesión: ${e.message}", Toast.LENGTH_LONG).show()
        }
        finish()
    }

    /** Deja el navegador interno sin cookies, datos ni historial. */
    private fun limpiarNavegador() {
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
        WebStorage.getInstance().deleteAllData()
    }

    override fun onDestroy() {
        web?.apply {
            stopLoading()
            clearHistory()
            clearCache(true)
            clearFormData()
            destroy()
        }
        web = null
        limpiarNavegador()
        super.onDestroy()
    }

    companion object {
        fun esDominioInstagram(h: String): Boolean {
            val host = h.lowercase()
            return host == "instagram.com" || host.endsWith(".instagram.com")
        }

        fun esDominioPermitido(h: String): Boolean {
            val host = h.lowercase()
            return esDominioInstagram(host) || host == "facebook.com" || host.endsWith(".facebook.com")
        }
    }
}
