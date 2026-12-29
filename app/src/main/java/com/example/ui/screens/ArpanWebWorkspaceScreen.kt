package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.AccountEntity
import com.example.data.LabPermission
import com.example.data.SavedSessionEntity
import org.json.JSONObject
import java.io.ByteArrayInputStream

private const val LOCAL_APP_HOST = "arpanpatholab.local"
private const val LOCAL_APP_URL = "https://$LOCAL_APP_HOST/index.html"

private val OriginalLabNavy = Color(0xFF0B3B7A)
private val OriginalLabTeal = Color(0xFF006B75)

data class PendingFileSave(
    val filename: String,
    val mimeType: String,
    val bytes: ByteArray,
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArpanWebWorkspaceScreen(
    activeAccount: AccountEntity,
    savedAdmins: List<Pair<SavedSessionEntity, AccountEntity>>,
    onOpenAdminSheet: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onLockApp: () -> Unit,
    onLogout: (Boolean) -> Unit,
    onNotify: (String) -> Unit,
    onRegisterStorageBridge: (
        exporter: (callback: (String) -> Unit) -> Unit,
        importer: (json: String, callback: (Int) -> Unit) -> Unit,
    ) -> Unit,
    onWorkspaceDataChanged: () -> Unit = {},
    onOpenCloudSync: () -> Unit = {},
    isSupabaseSyncing: Boolean = false,
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pcFitMode by remember { mutableStateOf(true) }
    var menuExpanded by remember { mutableStateOf(false) }

    // JS Dialog states
    var jsAlertMsg by remember { mutableStateOf<Pair<String, JsResult>?>(null) }
    var jsConfirmMsg by remember { mutableStateOf<Pair<String, JsResult>?>(null) }
    var jsPromptState by remember { mutableStateOf<Triple<String, String, JsPromptResult>?>(null) }

    // File chooser for <input type="file"> inside original HTML
    var fileUploadCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        fileUploadCallback?.onReceiveValue(uris.toTypedArray())
        fileUploadCallback = null
    }

    // SAF save launcher for blob:/data: downloads triggered from HTML
    var pendingSave by remember { mutableStateOf<PendingFileSave?>(null) }
    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val item = pendingSave
        if (uri != null && item != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(item.bytes)
                }
                onNotify("Saved ${item.filename}")
            } catch (e: Exception) {
                onNotify("Save failed: ${e.message ?: "unknown error"}")
            }
        }
        pendingSave = null
    }

    fun triggerNativePrint(title: String) {
        val wv = webViewRef ?: return
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = title.ifBlank { "ARPAN PATHO LAB Report" }
        val adapter = wv.createPrintDocumentAdapter(jobName)
        printManager.print(
            jobName,
            adapter,
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build(),
        )
    }

    val canPrint = activeAccount.hasPermission(LabPermission.REPORT_PRINTING)
    val isAdmin = activeAccount.roleEnum.isAdminLike

    // Allow Android back button to navigate inside WebView or prompt logout safely
    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onOpenAdminSheet()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("AndroidLabBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B2F57))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Exact Original ARPAN PATHO LAB HTML Workspace — full-bleed with zero extra top bar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B2F57)),
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("arpan_original_webview"),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#0B2F57"))
                        overScrollMode = WebView.OVER_SCROLL_NEVER
                        isHorizontalScrollBarEnabled = false
                        isVerticalScrollBarEnabled = true
                        setInitialScale(0)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            @Suppress("DEPRECATION")
                            databaseEnabled = true
                            allowFileAccess = false
                            allowContentAccess = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun requestPrint(title: String) {
                                    post {
                                        if (activeAccount.hasPermission(LabPermission.REPORT_PRINTING)) {
                                            triggerNativePrint(title)
                                        } else {
                                            Toast.makeText(ctx, "Printing permission is restricted for your account.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun saveFileBase64(filename: String, mimeType: String, base64Data: String) {
                                    post {
                                        try {
                                            val decoded = Base64.decode(base64Data, Base64.DEFAULT)
                                            val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "arpan_export.bin" }
                                            pendingSave = PendingFileSave(safeName, mimeType, decoded)
                                            saveFileLauncher.launch(safeName)
                                        } catch (e: Exception) {
                                            Toast.makeText(ctx, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun openExternalUrl(url: String) {
                                    post {
                                        try {
                                            val parsed = Uri.parse(url)
                                            val scheme = parsed.scheme?.lowercase()
                                            if (scheme == "https" || scheme == "http" || scheme == "mailto" || scheme == "tel") {
                                                val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                ctx.startActivity(intent)
                                            }
                                        } catch (_: Exception) {
                                            Toast.makeText(ctx, "No app available to open link.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun copyText(text: String) {
                                    post {
                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("ARPAN PATHO LAB", text))
                                        onNotify("Copied to clipboard.")
                                    }
                                }

                                @JavascriptInterface
                                fun onWorkspaceDataChanged() {
                                    post {
                                        onWorkspaceDataChanged()
                                    }
                                }
                            },
                            "AndroidLabBridge",
                        )

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val uri = request?.url ?: return null
                                if (uri.scheme == "https" && uri.host == LOCAL_APP_HOST) {
                                    val path = uri.path ?: "/index.html"
                                    if (path == "/" || path == "/index.html") {
                                        return try {
                                            val stream = ctx.assets.open("arpan_lab.html")
                                            WebResourceResponse("text/html", "UTF-8", stream)
                                        } catch (_: Exception) {
                                            WebResourceResponse(
                                                "text/plain",
                                                "UTF-8",
                                                404,
                                                "Not Found",
                                                emptyMap(),
                                                ByteArrayInputStream("Asset missing".toByteArray()),
                                            )
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url ?: return false
                                if (uri.scheme == "https" && uri.host == LOCAL_APP_HOST) return false
                                if (uri.scheme == "about" || uri.scheme == "data" || uri.scheme == "blob") return false
                                if (uri.scheme == "https" || uri.scheme == "http" || uri.scheme == "mailto" || uri.scheme == "tel") {
                                    try {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        })
                                    } catch (_: Exception) { }
                                    return true
                                }
                                return true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                val safeName = JSONObject.quote(activeAccount.fullName)
                                val safeRole = JSONObject.quote(activeAccount.roleEnum.label)
                                view?.evaluateJavascript(
                                    "window.__ARPAN_NATIVE_USER__={name:$safeName,role:$safeRole,isAdmin:${activeAccount.roleEnum.isAdminLike}};window.__arpanEnsureSingleWorkspace&&window.__arpanEnsureSingleWorkspace();",
                                    null,
                                )
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                if (result != null) {
                                    jsAlertMsg = (message ?: "") to result
                                    return true
                                }
                                return super.onJsAlert(view, url, message, result)
                            }

                            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                if (result != null) {
                                    jsConfirmMsg = (message ?: "") to result
                                    return true
                                }
                                return super.onJsConfirm(view, url, message, result)
                            }

                            override fun onJsPrompt(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                defaultValue: String?,
                                result: JsPromptResult?,
                            ): Boolean {
                                if (result != null) {
                                    jsPromptState = Triple(message ?: "", defaultValue ?: "", result)
                                    return true
                                }
                                return super.onJsPrompt(view, url, message, defaultValue, result)
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?,
                            ): Boolean {
                                fileUploadCallback?.onReceiveValue(null)
                                fileUploadCallback = filePathCallback
                                val accept = fileChooserParams?.acceptTypes?.filter { it.isNotBlank() }?.toTypedArray()
                                val types = if (accept.isNullOrEmpty()) arrayOf("*/*") else accept
                                fileChooserLauncher.launch(types)
                                return true
                            }
                        }

                        setDownloadListener { url, _, _, mimeType, _ ->
                            if (url.startsWith("data:")) {
                                val comma = url.indexOf(',')
                                if (comma > 0) {
                                    val b64 = url.substring(comma + 1)
                                    val bytes = try { Base64.decode(b64, Base64.DEFAULT) } catch (_: Exception) { return@setDownloadListener }
                                    val ext = when {
                                        mimeType.contains("pdf") -> "pdf"
                                        mimeType.contains("json") -> "json"
                                        mimeType.contains("csv") -> "csv"
                                        mimeType.contains("png") -> "png"
                                        else -> "bin"
                                    }
                                    val fname = "arpan_export_${System.currentTimeMillis()}.$ext"
                                    pendingSave = PendingFileSave(fname, mimeType, bytes)
                                    saveFileLauncher.launch(fname)
                                }
                            }
                        }

                        webViewRef = this
                        onRegisterStorageBridge(
                            { callback ->
                                post {
                                    evaluateJavascript("window.__arpanExportStorage ? window.__arpanExportStorage() : '{}'") { raw ->
                                        val decoded = decodeJsString(raw)
                                        callback(decoded)
                                    }
                                }
                            },
                            { json, callback ->
                                post {
                                    val quoted = JSONObject.quote(json)
                                    evaluateJavascript("window.__arpanImportStorage ? window.__arpanImportStorage($quoted) : 0") { raw ->
                                        callback(raw?.toIntOrNull() ?: 0)
                                    }
                                }
                            },
                        )

                        loadUrl(LOCAL_APP_URL)
                    }
                },
                update = { wv ->
                    val safeName = JSONObject.quote(activeAccount.fullName)
                    val safeRole = JSONObject.quote(activeAccount.roleEnum.label)
                    wv.evaluateJavascript(
                        "window.__ARPAN_NATIVE_USER__={name:$safeName,role:$safeRole,isAdmin:${activeAccount.roleEnum.isAdminLike}};",
                        null,
                    )
                },
            )
        }

        // Unobtrusive floating account/menu pill (48.dp touch target) — keeps screen full-bleed like reference PDF
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp),
        ) {
            val initial = activeAccount.fullName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
            Surface(
                color = OriginalLabNavy.copy(alpha = 0.88f),
                contentColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, Color(0x667DD3FC)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .clickable(onClick = { menuExpanded = true })
                    .testTag("workspace_menu_btn"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(OriginalLabTeal, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (isSupabaseSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF2DD4BF),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(Color(0xFF2DD4BF), CircleShape),
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        text = activeAccount.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isSupabaseSyncing) {
                            "${activeAccount.roleEnum.label} • Syncing…"
                        } else {
                            "${activeAccount.roleEnum.label} • Offline Ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider()
                if (isAdmin && savedAdmins.isNotEmpty()) {
                    savedAdmins.forEach { (s, a) ->
                        DropdownMenuItem(
                            text = { Text("Switch → ${a.fullName}") },
                            leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSwitchAccount(s.sessionToken)
                            },
                        )
                    }
                    HorizontalDivider()
                }
                DropdownMenuItem(
                    text = { Text(if (isAdmin) "Accounts, Staff & Backup" else "My Account & Backup") },
                    leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null) },
                    modifier = Modifier.testTag("open_admin_hub_btn"),
                    onClick = {
                        menuExpanded = false
                        onOpenAdminSheet()
                    },
                )
                if (isAdmin) {
                    DropdownMenuItem(
                        text = { Text("Supabase Cloud Sync") },
                        leadingIcon = { Icon(Icons.Outlined.CloudSync, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onOpenCloudSync()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(if (pcFitMode) "Zoom & Pan Mode" else "PC Exact Fit (1600px)") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (pcFitMode) Icons.Outlined.ZoomIn else Icons.Outlined.FitScreen,
                            contentDescription = null,
                        )
                    },
                    modifier = Modifier.testTag("webview_fit_toggle_btn"),
                    onClick = {
                        menuExpanded = false
                        pcFitMode = !pcFitMode
                        webViewRef?.evaluateJavascript(
                            "window.__arpanSetFitMode && window.__arpanSetFitMode($pcFitMode);",
                            null,
                        )
                        onNotify(if (pcFitMode) "PC Exact Fit (1600px)" else "Zoom & Pan Mode")
                    },
                )
                if (canPrint) {
                    DropdownMenuItem(
                        text = { Text("Print / Save PDF") },
                        leadingIcon = { Icon(Icons.Outlined.Print, contentDescription = null) },
                        modifier = Modifier.testTag("webview_print_btn"),
                        onClick = {
                            menuExpanded = false
                            triggerNativePrint("ARPAN PATHO LAB Report")
                        },
                    )
                }
                HorizontalDivider()
                if (isAdmin) {
                    DropdownMenuItem(
                        text = { Text("Sign Out (Keep Saved)") },
                        leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onLogout(true)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Logout") },
                    leadingIcon = { Icon(Icons.Outlined.Logout, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onLogout(false)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Lock App") },
                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onLockApp()
                    },
                )
            }
        }
    }

    // Native Material 3 dialogs for window.alert / confirm / prompt inside HTML workspace
    jsAlertMsg?.let { (msg, res) ->
        AlertDialog(
            onDismissRequest = { res.confirm(); jsAlertMsg = null },
            title = { Text("ARPAN PATHO LAB") },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = { res.confirm(); jsAlertMsg = null }) { Text("OK") }
            },
        )
    }

    jsConfirmMsg?.let { (msg, res) ->
        AlertDialog(
            onDismissRequest = { res.cancel(); jsConfirmMsg = null },
            title = { Text("Confirm Action") },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = { res.confirm(); jsConfirmMsg = null }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { res.cancel(); jsConfirmMsg = null }) { Text("Cancel") }
            },
        )
    }

    jsPromptState?.let { (msg, defaultVal, res) ->
        var input by remember(msg, defaultVal) { mutableStateOf(defaultVal) }
        AlertDialog(
            onDismissRequest = { res.cancel(); jsPromptState = null },
            title = { Text("ARPAN PATHO LAB") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { res.confirm(input); jsPromptState = null }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { res.cancel(); jsPromptState = null }) { Text("Cancel") }
            },
        )
    }
}

private fun decodeJsString(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return "{}"
    return try {
        org.json.JSONTokener(raw).nextValue() as? String ?: raw
    } catch (_: Exception) {
        "{}"
    }
}
