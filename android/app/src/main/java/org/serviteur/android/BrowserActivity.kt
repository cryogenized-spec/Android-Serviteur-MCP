package org.serviteur.android

import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import org.mozilla.geckoview.WebResponse
import android.os.Bundle
import android.text.InputType
import android.widget.*
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import java.net.URI
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.mozilla.geckoview.ScreenLength
import org.mozilla.geckoview.WebExtension
import java.util.UUID

/** One user-opened GeckoView browser. Remote requests operate only while it is visible. */
class BrowserActivity : Activity() {
    companion object {
        private var runtime: GeckoRuntime? = null
        // Accessed exclusively on Android's main thread.
        private var visibleBrowser: BrowserActivity? = null
        fun execute(tool: String, args: JSONObject): JSONObject {
            val browser = visibleBrowser ?: error("Open the Serviteur browser on the phone first")
            check(SessionService.active && SessionService.notificationVisibilityAllowed(browser)) {
                "Visible session notification is required"
            }
            return browser.executeVisible(tool, args)
        }
        /** Capture only the visible, explicitly shared Serviteur browser surface. */
        fun captureVisible(): JSONObject {
            val future = CompletableFuture<Bitmap>()
            val handler = Handler(Looper.getMainLooper())
            check(handler.post {
                if (future.isDone) return@post
                try {
                    val browser = visibleBrowser ?: error("Open the Serviteur browser")
                    check(SessionService.active && browser.hasWindowFocus() &&
                        SessionService.notificationVisibilityAllowed(browser))
                    val page = browser.location
                    browser.view.capturePixels().then(
                        { bitmap ->
                            if (bitmap != null && visibleBrowser === browser && browser.hasWindowFocus() && SessionService.active && browser.location == page) future.complete(bitmap)
                            else future.completeExceptionally(IllegalStateException("Browser visibility or page changed"))
                            GeckoResult<Void>()
                        },
                        { error -> future.completeExceptionally(error); GeckoResult<Void>() }
                    )
                } catch (e: Exception) { future.completeExceptionally(e) }
            })
            val bitmap = try { future.get(4, TimeUnit.SECONDS) } finally { future.cancel(false) }
            val ratio = minOf(1.0, 1280.0 / maxOf(bitmap.width, bitmap.height))
            val scaled = if (ratio < 1.0) Bitmap.createScaledBitmap(bitmap,
                maxOf(1, (bitmap.width * ratio).toInt()), maxOf(1, (bitmap.height * ratio).toInt()), true) else bitmap
            try {
                val out = ByteArrayOutputStream()
                check(scaled.compress(Bitmap.CompressFormat.JPEG, 75, out))
                val data = out.toByteArray()
                check(data.size <= 1500000)
                return JSONObject().put("mimeType", "image/jpeg").put("base64", Base64.encodeToString(data, Base64.NO_WRAP))
                    .put("width", scaled.width).put("height", scaled.height)
            } finally { if (scaled !== bitmap) scaled.recycle(); bitmap.recycle() }
        }
        fun endPageSharing() { visibleBrowser?.revokePage() }
        fun pageCommand(tool: String, args: JSONObject): JSONObject {
            val result = CompletableFuture<JSONObject>()
            val handler = Handler(Looper.getMainLooper())
            check(handler.post {
                if (result.isDone) return@post
                try {
                    val browser = visibleBrowser ?: error("Open the Serviteur browser")
                    check(SessionService.active && browser.hasWindowFocus() && browser.pageSharing &&
                        SessionService.notificationVisibilityAllowed(browser)) {
                        "Visible session notification is required"
                    }
                    val port = browser.pagePort ?: error("Page extension not connected; reload the page")
                    val url = browser.location ?: error("No page")
                    check(validUrl(url) && sameOrigin(port.sender.url, url) && !browser.loading)
                    val id = UUID.randomUUID().toString()
                    check(browser.pendingPage == null)
                    val message = JSONObject(args.toString()).put("id", id).put("tool", tool).put("url", url)
                    // Authorize *before* reserving the pending slot. A denied
                    // command cannot leave page controls permanently blocked.
                    check(SessionService.active && SessionService.notificationVisibilityAllowed(browser)) {
                        "Visible session notification is required"
                    }
                    val pending = PendingPage(id, result, port, url)
                    browser.pendingPage = pending
                    try {
                        port.postMessage(message)
                        handler.postDelayed({
                            if (browser.pendingPage === pending) {
                                browser.pendingPage = null
                                result.completeExceptionally(IllegalStateException("Page response timed out"))
                            }
                        }, 3500)
                    } catch (e: Exception) {
                        if (browser.pendingPage === pending) browser.pendingPage = null
                        throw e
                    }
                } catch (e: Exception) { result.completeExceptionally(e) }
            })
            return try { result.get(4, TimeUnit.SECONDS) } finally { result.cancel(false) }
        }
        private fun validUrl(url: String): Boolean = runCatching {
            val parsed = URI(url)
            parsed.scheme.equals("https", true) && !parsed.host.isNullOrBlank() &&
                parsed.rawUserInfo == null
        }.getOrDefault(false)
        /** The native sender URL may be a pre-pushState snapshot of the same document.
         * The content script also checks the actual current location on each command. */
        private fun sameOrigin(senderUrl: String, currentUrl: String): Boolean = runCatching {
            val a = URI(senderUrl)
            val b = URI(currentUrl)
            validUrl(senderUrl) && validUrl(currentUrl) &&
                a.scheme.equals(b.scheme, ignoreCase = true) &&
                a.host.equals(b.host, ignoreCase = true) && a.port == b.port
        }.getOrDefault(false)
        private fun displayUrl(url: String?): String? = runCatching {
            val parsed = URI(url ?: return null)
            URI(parsed.scheme, null, parsed.host, parsed.port, parsed.path, null, null).toASCIIString()
        }.getOrNull()
    }
    private data class PendingPage(val id: String, val result: CompletableFuture<JSONObject>, val port: WebExtension.Port, val url: String)
    private var pendingPage: PendingPage? = null
    private var pagePort: WebExtension.Port? = null
    private var pageSharing = false
    private var extensionReady = false
    private lateinit var sharePage: CheckBox
    private fun revokePage() {
        pageSharing = false
        if (::sharePage.isInitialized) sharePage.isChecked = false
        pendingPage?.result?.completeExceptionally(IllegalStateException("Page sharing ended"))
        pendingPage = null
    }
    private fun installPageBridge(engine: GeckoRuntime, target: GeckoSession) {
        engine.webExtensionController.ensureBuiltIn("resource://android/assets/page-controls/", "page-controls@serviteur.local").accept(
            { extension ->
                if (extension == null || isDestroyed) return@accept
                target.webExtensionController.setMessageDelegate(extension, object : WebExtension.MessageDelegate {
                    override fun onConnect(port: WebExtension.Port) {
                        if (port.sender.session !== target || !port.sender.isTopLevel || !validUrl(port.sender.url)) return
                        pagePorts[target] = port
                        if (this@BrowserActivity.session === target) pagePort = port
                        port.setDelegate(object : WebExtension.PortDelegate {
                            override fun onPortMessage(message: Any, port: WebExtension.Port) {
                                val p = pendingPage ?: return
                                if (p.port !== port || message !is JSONObject || message.optString("id") != p.id) return
                                pendingPage = null
                                if (!SessionService.active || !SessionService.notificationVisibilityAllowed(this@BrowserActivity) ||
                                    visibleBrowser !== this@BrowserActivity || !hasWindowFocus() || !pageSharing ||
                                    location != p.url || !sameOrigin(port.sender.url, p.url)) {
                                    p.result.completeExceptionally(IllegalStateException("Page changed or sharing ended"))
                                    return
                                }
                                val value = message.optJSONObject("result")
                                if (value == null || value.toString().length > 100000) p.result.completeExceptionally(IllegalStateException("Invalid page response"))
                                else p.result.complete(value)
                            }
                            override fun onDisconnect(port: WebExtension.Port) {
                                if (pagePorts[target] === port) pagePorts.remove(target)
                                if (pagePort === port) { pagePort = null; revokePage() }
                            }
                        })
                    }
                }, "serviteurPage")
                extensionReady = true
                sharePage.isEnabled = true
            },
            { _ -> if (!isDestroyed) status.text = "Page extension unavailable; basic browser still works" }
        )
    }
    private data class BrowserTab(
        val session: GeckoSession,
        var url: String? = null,
        var label: String = "",
        var loading: Boolean = false,
        var lastSuccess: Boolean? = null,
        var back: Boolean = false,
        var forward: Boolean = false
    )
    private var session = GeckoSession()
    private val tabs = mutableListOf<BrowserTab>()
    private val pagePorts = mutableMapOf<GeckoSession,WebExtension.Port>()
    private var activeTab = 0
    private fun tab(session: GeckoSession): BrowserTab? = tabs.firstOrNull { it.session === session }
    private fun selectTab(index: Int): JSONObject {
        require(index in tabs.indices)
        if (index == activeTab) return tabSummary()
        revokePage()
        tabs[activeTab].apply {
            url=location; label=title; loading=this@BrowserActivity.loading
            lastSuccess=lastLoadSuccess; back=canBack; forward=canForward
        }
        view.releaseSession()
        activeTab = index
        val target = tabs[index]
        session = target.session
        location = target.url; title=target.label; loading=target.loading
        lastLoadSuccess=target.lastSuccess; canBack=target.back; canForward=target.forward
        pagePort=pagePorts[session]
        address.setText(location.orEmpty())
        status.text = if (loading) "Loading..." else title.ifBlank { "Tab " + (index+1) }
        view.setSession(session)
        return tabSummary()
    }
    private fun newTab(): JSONObject {
        val engine = runtime ?: error("Browser runtime not initialized")
        val next = GeckoSession()
        tabs.add(BrowserTab(next))
        configureSession(next)
        next.open(engine)
        selectTab(tabs.lastIndex)
        installPageBridge(engine, next)
        next.loadUri("about:blank")
        return tabSummary()
    }
    private fun closeTab(index: Int): JSONObject {
        require(index in tabs.indices)
        if (tabs.size == 1) {
            revokePage()
            session.loadUri("about:blank")
            return tabSummary()
        }
        val target = tabs[index]
        if (index == activeTab) selectTab(if (index == tabs.lastIndex) index-1 else index+1)
        tabs.remove(target)
        if (index < activeTab) activeTab--
        pagePorts.remove(target.session)
        if (target.session.isOpen) target.session.close()
        return tabSummary()
    }
    private fun tabSummary(): JSONObject = JSONObject()
        .put("activeTab",activeTab).put("tabs",org.json.JSONArray(tabs.mapIndexed { i,t ->
            JSONObject().put("index",i).put("title",t.label)
                .put("url",displayUrl(t.url) ?: JSONObject.NULL)
                .put("active",i == activeTab)
        }))
    private var pendingUpload: Pair<GeckoSession.PromptDelegate.FilePrompt, GeckoResult<GeckoSession.PromptDelegate.PromptResponse>>? = null
    private val FILE_PICKER = 601
    private lateinit var view: GeckoView
    private lateinit var address: EditText
    private lateinit var status: TextView
    private var location: String? = null
    private var title = ""
    private var loading = false
    private var lastLoadSuccess: Boolean? = null
    private var canBack = false
    private var canForward = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        address = EditText(this).apply {
            hint = "https://example.org"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            isSaveEnabled = false
        }
        status = TextView(this).apply { text = "Serviteur browser · independent profile" }
        controls.addView(address, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        controls.addView(Button(this).apply { text = "Go"; setOnClickListener {
            val url = address.text.toString().trim()
            if (validUrl(url)) navigate(url) else status.text = "Enter a valid HTTPS address"
        } })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply { text = "Back"; setOnClickListener { if (canBack) session.goBack() } })
        actions.addView(Button(this).apply { text = "Forward"; setOnClickListener { if (canForward) session.goForward() } })
        actions.addView(Button(this).apply { text = "Reload"; setOnClickListener { session.reload() } })
        actions.addView(Button(this).apply { text = "Close"; setOnClickListener { finish() } })
        panel.addView(controls)
        panel.addView(actions)
        val tabActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabActions.addView(Button(this).apply { text = "New tab"; setOnClickListener { newTab() } })
        tabActions.addView(Button(this).apply { text = "Prev"; setOnClickListener {
            if (activeTab > 0) selectTab(activeTab-1)
        } })
        tabActions.addView(Button(this).apply { text = "Next"; setOnClickListener {
            if (activeTab < tabs.lastIndex) selectTab(activeTab+1)
        } })
        tabActions.addView(Button(this).apply { text = "Close tab"; setOnClickListener { closeTab(activeTab) } })
        panel.addView(tabActions)
        panel.addView(status)
        sharePage = CheckBox(this).apply {
            text = "Allow AI to inspect and interact with this page"
            isEnabled = false
            setOnCheckedChangeListener { _, checked ->
                pageSharing = checked && SessionService.active && extensionReady && !loading && location?.let { validUrl(it) } == true
                if (checked && !pageSharing) isChecked = false
                if (!checked) {
                    pendingPage?.result?.completeExceptionally(IllegalStateException("Page sharing ended"))
                    pendingPage = null
                }
            }
        }
        panel.addView(sharePage)
        view = GeckoView(this)
        panel.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(panel)
        tabs.add(BrowserTab(session))
        configureSession(session)
        val engine = runtime ?: GeckoRuntime.create(applicationContext).also { runtime = it }
        session.open(engine)
        installPageBridge(engine, session)
        view.setSession(session)
        session.loadUri("about:blank")
    }
    private fun configureSession(target: GeckoSession) {
        target.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, newTitle: String?) {
                tab(session)?.label = newTitle.orEmpty()
                if (session === this@BrowserActivity.session) title = newTitle.orEmpty()
            }
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                if (session !== this@BrowserActivity.session || !hasWindowFocus() || !validUrl(response.uri)) {
                    status.text = "Download URL unavailable or browser not visible"
                    return
                }
                try {
                    val url = response.uri
                    val name = URLUtil.guessFileName(url,null,null)
                        .replace(Regex("[^A-Za-z0-9._-]"),"_").take(180).ifBlank { "download" }
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setTitle(name)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name)
                    val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    status.text = "Download queued in Android Downloads (browser cookies not shared)"
                } catch (_: Exception) {
                    status.text = "Download not supported by this provider"
                }
            }
        })
        target.setPromptDelegate(object : GeckoSession.PromptDelegate {
            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (session !== this@BrowserActivity.session || !hasWindowFocus() || pendingUpload != null) return GeckoResult.fromValue(prompt.dismiss())
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                pendingUpload = prompt to result
                try {
                    val acceptedTypes = prompt.mimeTypes
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = if (acceptedTypes != null && acceptedTypes.size == 1) acceptedTypes[0] else "*/*"
                        if (acceptedTypes != null && acceptedTypes.size > 1) putExtra(Intent.EXTRA_MIME_TYPES,acceptedTypes)
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE,prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivityForResult(intent,FILE_PICKER)
                } catch (_: Exception) {
                    pendingUpload = null
                    result.complete(prompt.dismiss())
                }
                return result
            }
        })
        target.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab(session)?.back = canGoBack
                if (session === this@BrowserActivity.session) this@BrowserActivity.canBack = canGoBack
            }
            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab(session)?.forward = canGoForward
                if (session === this@BrowserActivity.session) this@BrowserActivity.canForward = canGoForward
            }
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(if (validUrl(request.uri) || request.uri == "about:blank") AllowOrDeny.ALLOW else AllowOrDeny.DENY)
            }
            override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
                tab(session)?.url = url
                if (session === this@BrowserActivity.session) {
                    if (location != url) revokePage()
                    location = url
                    if (!address.hasFocus()) address.setText(url.orEmpty())
                }
            }
        })
        target.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab(session)?.apply { loading = true; lastSuccess = null; label = "" }
                if (session === this@BrowserActivity.session) {
                    revokePage()
                    loading = true
                    lastLoadSuccess = null
                    title = ""
                    status.text = "Loading…"
                }
            }
            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab(session)?.apply { loading = false; lastSuccess = success }
                if (session === this@BrowserActivity.session) {
                    loading = false
                    lastLoadSuccess = success
                    status.text = if (success) "Page loaded" else "Page load failed"
                }
            }
        })
    }
    private fun navigate(url: String) {
        require(validUrl(url)) { "Only HTTPS browser navigation is supported" }
        loading = true
        lastLoadSuccess = null
        session.loadUri(url)
    }
    private fun snapshot(): JSONObject = JSONObject()
        .put("url", displayUrl(location) ?: JSONObject.NULL)
        .put("title", title).put("loading", loading)
        .put("lastLoadSuccess", lastLoadSuccess ?: JSONObject.NULL)
        .put("canGoBack", canBack).put("canGoForward", canForward)
        .put("visible", true).put("urlQueryAndFragmentOmitted", true)
        .put("pageBridgeReady", extensionReady && pagePort != null).put("pageSharing", pageSharing)
        .put("activeTab",activeTab).put("tabCount",tabs.size)
    private fun executeVisible(tool: String, args: JSONObject): JSONObject {
        if (tool == "browser_tabs_list") { require(args.length() == 0); return tabSummary() }
        if (tool == "browser_tab_new") { require(args.length() == 0); return newTab() }
        if (tool == "browser_tab_select" || tool == "browser_tab_close") {
            require(args.length() == 1 && args.opt("index") is Int)
            val index = args.getInt("index")
            return if (tool == "browser_tab_select") selectTab(index) else closeTab(index)
        }
        if (tool == "browser_navigate") {
            require(args.length() == 1 && args.opt("url") is String)
            navigate(args.getString("url"))
            return JSONObject().put("accepted", true).put("completion", "Use browser_status to check page load")
        }
        if (tool == "browser_scroll") {
            require(args.length() == 2 && args.opt("x") is Number && args.opt("y") is Number)
            val x = args.getDouble("x"); val y = args.getDouble("y")
            require(x.isFinite() && y.isFinite() && x in -3.0..3.0 && y in -3.0..3.0)
            check(hasWindowFocus())
            session.panZoomController.scrollBy(ScreenLength.fromVisualViewportWidth(x), ScreenLength.fromVisualViewportHeight(y))
            return JSONObject().put("accepted", true)
        }
        require(args.length() == 0)
        when (tool) {
            "browser_status" -> return snapshot()
            "browser_back" -> { check(canBack) { "No previous page" }; session.goBack() }
            "browser_forward" -> { check(canForward) { "No next page" }; session.goForward() }
            "browser_reload" -> session.reload()
            "browser_stop" -> session.stop()
            else -> error("Unknown browser tool")
        }
        return JSONObject().put("accepted", true).put("completion", "Use browser_status to check page load")
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if (requestCode != FILE_PICKER) return
        val pending = pendingUpload ?: return
        pendingUpload = null
        val prompt = pending.first
        val result = pending.second
        if (resultCode != RESULT_OK || data == null) {
            result.complete(prompt.dismiss())
            return
        }
        val items = mutableListOf<Uri>()
        data.data?.let { items.add(it) }
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(items::add) }
        val approved = items.filter { it.scheme == "content" }.distinct()
        result.complete(when {
            approved.isEmpty() -> prompt.dismiss()
            approved.size == 1 -> prompt.confirm(this,approved.first())
            else -> prompt.confirm(this,approved.toTypedArray())
        })
    }
    override fun onResume() { super.onResume(); visibleBrowser = this }
    override fun onPause() { revokePage(); if (visibleBrowser === this) visibleBrowser = null; super.onPause() }
    override fun onDestroy() {
        pendingUpload?.let { runCatching { it.second.complete(it.first.dismiss()) } }
        pendingUpload = null
        revokePage()
        if (visibleBrowser === this) visibleBrowser = null
        if (::view.isInitialized) view.releaseSession()
        for (t in tabs.toList()) if (t.session.isOpen) t.session.close()
        tabs.clear()
        super.onDestroy()
    }
}
