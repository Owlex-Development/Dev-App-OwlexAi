package com.owlex.ai.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.owlex.ai.AppLog
import com.owlex.ai.linux.Distros
import com.owlex.ai.linux.LinuxEnv
import com.owlex.ai.projects.Projects
import com.owlex.ai.ui.components.Chip
import com.owlex.ai.ui.components.IconStyle
import com.owlex.ai.ui.components.RoundIconButton
import com.owlex.ai.ui.components.TopBar
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Every page is fetched here rather than by the WebView, so it can carry a policy that keeps
 * the page's own scripts on its own server: no sockets, fetches or frames to anywhere else,
 * which the WebView would not otherwise ask about. Redirects are followed only within the
 * project's ports.
 */
private const val POLICY =
    "default-src 'self' data: blob: 'unsafe-inline' 'unsafe-eval'; connect-src 'self'; " +
        "form-action 'self'; frame-src 'self' data: blob:; worker-src 'self' blob:; object-src 'none'; base-uri 'self'"

private fun blockedResponse() = WebResourceResponse(
    "text/plain", "utf-8", 403, "Blocked", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0))
)

private fun fetchLocal(request: WebResourceRequest, allowed: (Uri) -> Boolean): WebResourceResponse? {
  return try {
    var url = request.url.toString()
    var conn: HttpURLConnection
    var hops = 0
    while (true) {
        conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 5_000
            readTimeout = 60_000
            useCaches = false
            request.requestHeaders.forEach { (k, v) -> if (!k.equals("Cookie", true)) setRequestProperty(k, v) }
            CookieManager.getInstance().getCookie(url)?.let { setRequestProperty("Cookie", it) }
        }
        val code = conn.responseCode
        conn.headerFields["Set-Cookie"]?.forEach { CookieManager.getInstance().setCookie(url, it) }
        if (code !in 300..399) break
        val next = conn.getHeaderField("Location")?.let { URL(URL(url), it).toString() }
        conn.disconnect()
        if (next == null || !allowed(Uri.parse(next)) || ++hops > 5) return blockedResponse()
        url = next
    }
    val type = conn.contentType ?: "application/octet-stream"
    val mime = type.substringBefore(';').trim()
    val charset = Regex("charset=([^;]+)", RegexOption.IGNORE_CASE).find(type)?.groupValues?.get(1)?.trim()
    val headers = conn.headerFields
        .filterKeys { it != null && !it.equals("Content-Security-Policy", true) && !it.equals("Set-Cookie", true) &&
            !it.equals("Content-Length", true) && !it.equals("Transfer-Encoding", true) && !it.equals("Content-Encoding", true) }
        .mapValues { it.value.joinToString(", ") } + mapOf("Content-Security-Policy" to POLICY, "Cache-Control" to "no-store")
    val code = conn.responseCode
    val body = if (code >= 400) conn.errorStream ?: ByteArrayInputStream(ByteArray(0)) else conn.inputStream
    WebResourceResponse(mime, charset, code, conn.responseMessage?.takeIf { it.isNotBlank() } ?: "OK", headers, body)
} catch (e: Exception) {
    null
}
}

/** The Linuxes the browser can show: every ready project, then the Linux in use. */
@Composable
private fun browsableEnvs(): List<LinuxEnv.Env> {
    val projects by Projects.list.collectAsState()
    val states by Projects.states.collectAsState()
    val selected by LinuxEnv.selected.collectAsState()
    val linuxStates by LinuxEnv.states.collectAsState()
    val own = projects.filter { states[it.id] == Projects.State.Ready }.mapNotNull(Projects::envOf)
    val shared = Distros.byId(selected)?.takeIf { linuxStates[it.id] == LinuxEnv.State.Installed }?.let(LinuxEnv::envOf)
    return own + listOfNotNull(shared)
}

/**
 * A browser for what a Linux serves, and nothing else. It only opens the local ports that
 * Linux listens on: every other address (the internet, other projects, the phone) is
 * blocked, so a page can neither leave its project nor reach anything outside it. It keeps
 * no cookies, storage or cache once closed, and grants no file, camera or location access.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(startEnvKey: String?, onBack: () -> Unit) {
    val envs = browsableEnvs()
    var envKey by rememberSaveable { mutableStateOf(startEnvKey) }
    val env = envs.firstOrNull { it.key == envKey } ?: envs.firstOrNull()
    val scope = rememberCoroutineScope()

    var ports by remember { mutableStateOf<List<Int>>(emptyList()) }
    var port by rememberSaveable { mutableStateOf<Int?>(null) }
    var address by rememberSaveable { mutableStateOf("/") }
    var progress by remember { mutableIntStateOf(100) }
    var blocked by remember { mutableIntStateOf(0) }
    var lastBlocked by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    // Read by the WebView's threads: the ports this page may load from.
    val allowed = remember { java.util.concurrent.atomic.AtomicReference<Set<Int>>(emptySet()) }

    fun refreshPorts() {
        val e = env ?: return
        scope.launch {
            val live = withContext(Dispatchers.IO) { LinuxEnv.livePortsOf(e) }
            ports = live
            allowed.set(live.toSet())
            checked = true
            if (port !in live) port = live.lastOrNull()
        }
    }

    // A new Linux: look for its servers, and keep looking while none is up.
    LaunchedEffect(env?.key) {
        ports = emptyList(); allowed.set(emptySet()); port = null; checked = false; blocked = 0; lastBlocked = null
        while (true) {
            refreshPorts()
            delay(if (ports.isEmpty()) 2_000 else 8_000)
        }
    }

    fun urlOf(p: Int, path: String) = "http://127.0.0.1:$p" + (if (path.startsWith("/")) path else "/$path")

    fun isAllowed(uri: Uri): Boolean {
        val scheme = uri.scheme ?: return false
        if (scheme == "about" || scheme == "data" || scheme == "blob") return true
        if (scheme != "http" && scheme != "ws") return false
        val host = uri.host ?: return false
        if (host != "127.0.0.1" && host != "localhost") return false
        return uri.port in allowed.get()
    }

    // Opens the picked port.
    LaunchedEffect(port, webView) {
        val p = port ?: return@LaunchedEffect
        allowed.set(allowed.get() + p)
        webView?.loadUrl(urlOf(p, address))
    }

    // Leaves nothing behind.
    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading(); clearHistory(); clearCache(true); clearFormData(); destroy()
            }
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
    }

    if (canGoBack) BackHandler { webView?.goBack() }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        TopBar(
            title = "Browser",
            subtitle = env?.label?.let { "$it · isolated" },
            leading = { RoundIconButton(Iconsax.ArrowLeft, "Back", onClick = onBack) },
            trailing = { RoundIconButton(Iconsax.Refresh, "Reload", { refreshPorts(); webView?.reload() }) }
        )

        if (envs.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = OwlexSpace.md),
                horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
            ) {
                envs.forEach { e -> Chip(e.label, { envKey = e.key }, selected = e.key == env?.key) }
            }
            Spacer(Modifier.height(OwlexSpace.xs))
        }

        // Address: the port, then the path, which can be edited.
        Row(
            Modifier
                .padding(horizontal = OwlexSpace.md)
                .fillMaxWidth()
                .height(44.dp)
                .clip(OwlexRadius.PillShape)
                .background(OwlexColors.Surface)
                .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.PillShape)
                .padding(start = OwlexSpace.md, end = OwlexSpace.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🔒", style = OwlexType.Hint)
            Spacer(Modifier.width(6.dp))
            Text(
                port?.let { "localhost:$it" } ?: "localhost",
                style = OwlexType.Bar, color = OwlexColors.TextSecondary, maxLines = 1
            )
            BasicTextField(
                value = address,
                onValueChange = { address = it.replace(" ", "") },
                singleLine = true,
                textStyle = OwlexType.Bar.copy(color = OwlexColors.TextPrimary),
                cursorBrush = SolidColor(OwlexColors.Accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { port?.let { webView?.loadUrl(urlOf(it, address)) } }),
                modifier = Modifier.weight(1f)
            )
            RoundIconButton(Iconsax.ArrowRight, "Open", { port?.let { webView?.loadUrl(urlOf(it, address)) } }, size = 36.dp)
        }

        if (ports.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
                horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
            ) {
                ports.forEach { p -> Chip(":$p", { address = "/"; port = p }, selected = p == port) }
            }
        } else {
            Spacer(Modifier.height(OwlexSpace.xs))
        }
        if (progress < 100) LinearProgressIndicator(progress = { progress / 100f }, Modifier.fillMaxWidth().height(2.dp), color = OwlexColors.Accent, trackColor = OwlexColors.Background)
        else Spacer(Modifier.height(2.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            setGeolocationEnabled(false)
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            cacheMode = WebSettings.LOAD_NO_CACHE
                            saveFormData = false
                        }
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (isAllowed(request.url)) return false
                                blocked++
                                lastBlocked = request.url.toString()
                                AppLog.i("Browser", "Blocked a link out of the project: ${request.url.host}")
                                return true
                            }

                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                if (isAllowed(request.url)) {
                                    val scheme = request.url.scheme
                                    return if (scheme == "http" && request.method == "GET") fetchLocal(request, ::isAllowed) else null
                                }
                                view.post { blocked++; lastBlocked = request.url.toString() }
                                return blockedResponse()
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                url?.let { Uri.parse(it) }?.takeIf { it.host == "127.0.0.1" }?.let { u ->
                                    address = (u.encodedPath ?: "/") + (u.encodedQuery?.let { "?$it" } ?: "")
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                canGoBack = view.canGoBack()
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                            override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
                        }
                        setDownloadListener { _, _, _, _, _ -> }
                        webView = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (port == null) {
                // Nothing to show yet.
                Column(
                    Modifier.fillMaxSize().background(OwlexColors.Background).padding(OwlexSpace.xxl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Iconsax.Global, null, Modifier.size(36.dp), tint = OwlexColors.Accent)
                    Spacer(Modifier.height(OwlexSpace.md))
                    Text(
                        when {
                            env == null -> "No Linux yet"
                            !checked -> "Looking for servers…"
                            else -> "Nothing is running in ${env.label}"
                        },
                        style = OwlexType.Title, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(OwlexSpace.xs))
                    Text(
                        if (env == null) "Make a project or install a Linux first."
                        else "Ask Owly to start a web server (on port ${LinuxEnv.portOf(env)}). It shows here as soon as it is up.",
                        style = OwlexType.Hint, color = OwlexColors.TextSecondary, textAlign = TextAlign.Center
                    )
                }
            }
        }

        // What isolation stopped, in a quiet line at the bottom.
        if (blocked > 0) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { blocked = 0; lastBlocked = null }
                    .background(OwlexColors.Drawer)
                    .padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "🔒 Blocked $blocked request${if (blocked == 1) "" else "s"} leaving the project" +
                        (lastBlocked?.let { " · " + (Uri.parse(it).host ?: it) } ?: ""),
                    Modifier.weight(1f),
                    style = OwlexType.Hint, color = OwlexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
