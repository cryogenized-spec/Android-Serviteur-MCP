package org.serviteur.android

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.ComponentName
import android.app.KeyguardManager
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

/** On-demand assistive UI interaction. Android Accessibility must be enabled manually in Settings. */
class ServiteurAccessibilityService: AccessibilityService() {
    companion object {
        @Volatile private var connected: ServiteurAccessibilityService? = null // Android main thread
        private const val PREF = "serviteur_accessibility_control"
        /** Core APK intentionally omits this service from its installed manifest. */
        fun availableInBuild(context: Context): Boolean = runCatching {
            context.packageManager.getServiceInfo(
                ComponentName(context, ServiteurAccessibilityService::class.java), 0
            )
            true
        }.getOrDefault(false)
        private fun enabled(context: Context) = context.getSharedPreferences(PREF,Context.MODE_PRIVATE)
            .getBoolean("user_enabled",false)
        fun setUserEnabled(context: Context,on: Boolean) {
            check(context is MainActivity && MainActivity.visibleActivity === context && context.hasWindowFocus())
            check(!on || availableInBuild(context)) { "Screen control is unavailable in this Core build" }
            check(context.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit()
                .putBoolean("user_enabled",on).commit())
            if (!on) connected?.clearInspection()
        }
        fun status(context: Context): JSONObject = JSONObject()
            .put("availableInBuild", availableInBuild(context))
            .put("androidServiceEnabled",connected != null && availableInBuild(context))
            .put("localControlEnabled",enabled(context) && availableInBuild(context))
            .put("sessionConnected",SessionService.active)
            .put("scope","visible Android accessibility nodes only; no background logging or secure passwords")
        fun revokeSession() { connected?.clearInspection() }
        fun execute(tool: String,args: JSONObject): JSONObject {
            val service = connected ?: error("Enable Serviteur accessibility in Android settings")
            check(availableInBuild(service) && SessionService.active && enabled(service))
            check(!service.getSystemService(KeyguardManager::class.java).isDeviceLocked)
            return service.perform(tool,args)
        }
    }
    private var generation = ""
    private var appPackage = ""
    private val nodes = mutableMapOf<String,AccessibilityNodeInfo>()
    private fun clearInspection() {
        generation = ""
        appPackage = ""
        nodes.clear()
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = this
        clearInspection()
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Never persist or transmit events. Invalidate handles when the view changes.
        if (generation.isNotEmpty() && event != null &&
            event.eventType in listOf(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,AccessibilityEvent.TYPE_WINDOWS_CHANGED)) {
            clearInspection()
        }
    }
    override fun onInterrupt() { clearInspection() }
    override fun onDestroy() {
        if (connected === this) connected = null
        clearInspection()
        super.onDestroy()
    }
    private fun inspect(): JSONObject {
        val root = rootInActiveWindow ?: return JSONObject().put("status","no_accessible_window")
        clearInspection()
        generation = UUID.randomUUID().toString()
        appPackage = root.packageName?.toString().orEmpty()
        val elements = JSONArray()
        val queue: ArrayDeque<Pair<AccessibilityNodeInfo,Int>> = ArrayDeque()
        queue.add(root to 0)
        while (queue.isNotEmpty() && nodes.size < 120) {
            val (node,depth) = queue.removeFirst()
            if (!node.isVisibleToUser || node.isPassword) continue
            val canClick = node.isClickable
            val canFill = node.isEditable && node.isEnabled
            val canScroll = node.isScrollable
            val visibleLabel = if (node.isEditable) null else
                (node.contentDescription?.toString() ?: node.text?.toString())
                    ?.replace(Regex("\\s+")," ")?.take(220)
            if (canClick || canFill || canScroll || !visibleLabel.isNullOrBlank()) {
                val id = (nodes.size+1).toString()
                nodes[id] = node
                elements.put(JSONObject().put("id",id).put("className",node.className?.toString().orEmpty())
                    .put("label",visibleLabel ?: JSONObject.NULL)
                    .put("clickable",canClick).put("editable",canFill).put("scrollable",canScroll))
            }
            if (depth < 12) for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it to depth+1) }
            }
        }
        return JSONObject().put("status","ok").put("generation",generation)
            .put("package",appPackage).put("elements",elements)
            .put("truncated",queue.isNotEmpty())
    }
    private fun perform(tool: String,args: JSONObject): JSONObject {
        if (tool == "screen_control_inspect") {
            require(args.length() == 0)
            return inspect()
        }
        require(args.opt("generation") is String && args.opt("elementId") is String)
        check(args.getString("generation") == generation && generation.isNotEmpty())
        val currentRoot = rootInActiveWindow ?: error("No active window")
        check(currentRoot.packageName?.toString() == appPackage) { "Window changed; inspect again" }
        val node = nodes[args.getString("elementId")] ?: error("Unknown or stale element")
        check(node.refresh() && node.isVisibleToUser && node.isEnabled && !node.isPassword)
        val accepted = when (tool) {
            "screen_control_click" -> {
                require(args.length() == 2 && node.isClickable)
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            "screen_control_fill" -> {
                require(args.length() == 3 && node.isEditable && args.opt("text") is String)
                val value = args.getString("text")
                require(value.length <= 4096)
                val bundle = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value) }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,bundle)
            }
            "screen_control_scroll" -> {
                require(args.length() == 3 && node.isScrollable && args.opt("direction") is String)
                val action = when (args.getString("direction")) {
                    "forward" -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    "backward" -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    else -> error("Invalid direction")
                }
                node.performAction(action)
            }
            else -> error("Unknown screen control")
        }
        clearInspection()
        return JSONObject().put("accepted",accepted).put("requiresReinspection",true)
    }
}
