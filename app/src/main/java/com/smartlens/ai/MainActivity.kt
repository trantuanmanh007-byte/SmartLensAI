package com.smartlens.ai

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraOutputUri: Uri? = null
    private var pendingPermissionRequest: PermissionRequest? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: Pair<String, String>? = null

    private val appOriginHost = "appassets.androidplatform.net"
    private val appEntryUrl = "https://appassets.androidplatform.net/assets/index.html"
    private val lightBgColor = Color.parseColor("#F4F5F7")

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingPermissionRequest
        pendingPermissionRequest = null
        if (req != null) {
            runOnUiThread {
                if (granted) {
                    val allowed = req.resources.filter {
                        it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    }.toTypedArray()
                    if (allowed.isNotEmpty()) req.grant(allowed) else req.deny()
                } else {
                    req.deny()
                }
            }
        }
        if (granted) {
            webView.evaluateJavascript("window.__onCameraPermissionGranted && window.__onCameraPermissionGranted();", null)
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@registerForActivityResult

        if (result.resultCode != Activity.RESULT_OK) {
            callback.onReceiveValue(null)
            return@registerForActivityResult
        }

        val data = result.data
        val results = mutableListOf<Uri>()
        if (data?.clipData != null) {
            val clip = data.clipData!!
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { results.add(it) }
            }
        } else if (data?.data != null) {
            results.add(data.data!!)
        } else if (cameraOutputUri != null) {
            results.add(cameraOutputUri!!)
        }

        callback.onReceiveValue(if (results.isEmpty()) null else results.toTypedArray())
    }

    private fun applySystemBarStyle(dark: Boolean) {
        val barColor = if (dark) Color.parseColor("#111318") else lightBgColor
        @Suppress("DEPRECATION")
        window.statusBarColor = barColor
        @Suppress("DEPRECATION")
        window.navigationBarColor = barColor
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = !dark
        insetsController.isAppearanceLightNavigationBars = !dark
        if (::rootContainer.isInitialized) {
            rootContainer.setBackgroundColor(barColor)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarStyle(dark = false)

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(lightBgColor)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            setBackgroundColor(lightBgColor)
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(webView)
        setContentView(rootContainer)

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { v, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            windowInsets
        }

        tts = TextToSpeech(this, this)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url
                if (uri.host == appOriginHost) return false
                openExternalUri(uri)
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                val originHost = request.origin?.host
                if (originHost != appOriginHost) {
                    request.deny()
                    return
                }
                val needsVideo = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                if (!needsVideo) {
                    request.deny()
                    return
                }
                val hasCamera = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasCamera) {
                    runOnUiThread {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    }
                } else {
                    pendingPermissionRequest?.deny()
                    pendingPermissionRequest = request
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback

                val captureIntent = createCameraIntent()
                if (params?.isCaptureEnabled == true && captureIntent != null) {
                    return try {
                        fileChooserLauncher.launch(captureIntent)
                        true
                    } catch (e: Exception) {
                        filePathCallback?.onReceiveValue(null)
                        filePathCallback = null
                        false
                    }
                }

                val allowMultiple = params?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, allowMultiple)
                }

                val chooser = Intent(Intent.ACTION_CHOOSER).apply {
                    putExtra(Intent.EXTRA_INTENT, contentIntent)
                    putExtra(Intent.EXTRA_TITLE, "Chọn ảnh hoặc chụp mới")
                    if (captureIntent != null) {
                        putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(captureIntent))
                    }
                }

                return try {
                    fileChooserLauncher.launch(chooser)
                    true
                } catch (e: Exception) {
                    filePathCallback?.onReceiveValue(null)
                    filePathCallback = null
                    false
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.__handleBackButton ? window.__handleBackButton() : 'exit';") { value ->
                    val cleaned = value?.trim('"') ?: "exit"
                    if (cleaned != "handled") {
                        if (webView.canGoBack()) {
                            webView.goBack()
                        } else {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            }
        })

        webView.loadUrl(appEntryUrl)
    }

    private fun createCameraIntent(): Intent? {
        return try {
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            val dir = File(cacheDir, "camera_captures").apply { mkdirs() }
            val photoFile = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            cameraOutputUri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                photoFile
            )
            intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraOutputUri)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            intent
        } catch (e: Exception) {
            null
        }
    }

    private fun openExternalUri(uri: Uri): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale("vi", "VN")
            pendingSpeech?.let { (text, lang) ->
                pendingSpeech = null
                speakInternal(text, lang)
            }
        }
    }

    private fun speakInternal(text: String, lang: String) {
        val engine = tts ?: return
        val locale = when {
            lang.startsWith("vi") -> Locale("vi", "VN")
            lang.startsWith("en") -> Locale.US
            lang.startsWith("zh") -> Locale.SIMPLIFIED_CHINESE
            lang.startsWith("ja") -> Locale.JAPAN
            lang.startsWith("ko") -> Locale.KOREA
            lang.startsWith("fr") -> Locale.FRANCE
            lang.startsWith("de") -> Locale.GERMANY
            lang.startsWith("ru") -> Locale("ru", "RU")
            lang.startsWith("th") -> Locale("th", "TH")
            else -> Locale("vi", "VN")
        }
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale("vi", "VN"))
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "smartlens_tts")
    }

    override fun onPause() {
        super.onPause()
        webView.evaluateJavascript("window.__onAppPause && window.__onAppPause();", null)
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.evaluateJavascript("window.__onAppResume && window.__onAppResume();", null)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        webView.destroy()
        super.onDestroy()
    }

    inner class AndroidBridge {

        @JavascriptInterface
        fun isAndroidApp(): Boolean = true

        @JavascriptInterface
        fun setSystemBarTheme(isDark: Boolean) {
            runOnUiThread { applySystemBarStyle(isDark) }
        }

        @JavascriptInterface
        fun hasCameraPermission(): Boolean {
            return ContextCompat.checkSelfPermission(
                this@MainActivity,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        }

        @JavascriptInterface
        fun requestCameraPermission() {
            runOnUiThread {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        @JavascriptInterface
        fun copyText(text: String): Boolean {
            return try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SmartLensAI", text))
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun shareText(title: String, text: String) {
            runOnUiThread {
                try {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, title)
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    startActivity(Intent.createChooser(intent, "Chia sẻ qua"))
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun openExternalUrl(url: String): Boolean {
            return openExternalUri(Uri.parse(url))
        }

        @JavascriptInterface
        fun saveImage(dataUrl: String, filename: String): Boolean {
            return try {
                val commaIdx = dataUrl.indexOf(',')
                val base64Part = if (commaIdx >= 0) dataUrl.substring(commaIdx + 1) else dataUrl
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                val safeName = if (filename.endsWith(".png", true) || filename.endsWith(".jpg", true)) {
                    filename
                } else {
                    "$filename.png"
                }
                val mime = if (safeName.endsWith(".jpg", true)) "image/jpeg" else "image/png"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SmartLensAI")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return false
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                    true
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "SmartLensAI"
                    ).apply { mkdirs() }
                    FileOutputStream(File(dir, safeName)).use { it.write(bytes) }
                    true
                }
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun saveText(content: String, filename: String): Boolean {
            val safeName = if (filename.endsWith(".txt", true)) filename else "$filename.txt"
            val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            return saveBinaryFile(b64, safeName, "text/plain")
        }

        @JavascriptInterface
        fun saveBinaryFile(base64Data: String, filename: String, mimeType: String): Boolean {
            return try {
                val commaIdx = base64Data.indexOf(',')
                val rawB64 = if (commaIdx >= 0) base64Data.substring(commaIdx + 1) else base64Data
                val bytes = Base64.decode(rawB64, Base64.DEFAULT)
                val safeMime = mimeType.ifBlank { "application/octet-stream" }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, filename)
                        put(MediaStore.Downloads.MIME_TYPE, safeMime)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SmartLensAI")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return false
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                    true
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "SmartLensAI"
                    ).apply { mkdirs() }
                    FileOutputStream(File(dir, filename)).use { it.write(bytes) }
                    true
                }
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun connectWifi(ssid: String, password: String, security: String): Boolean {
            runOnUiThread {
                if (password.isNotBlank()) {
                    copyText(password)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        val builder = WifiNetworkSuggestion.Builder().setSsid(ssid)
                        val sec = security.uppercase(Locale.ROOT)
                        if (password.isNotBlank() && sec != "NOPASS" && sec != "OPEN") {
                            if (sec.contains("WPA3") || sec.contains("SAE")) {
                                builder.setWpa3Passphrase(password)
                            } else {
                                builder.setWpa2Passphrase(password)
                            }
                        }
                        val list = arrayListOf(builder.build())
                        val intent = Intent(Settings.ACTION_WIFI_ADD_NETWORKS).apply {
                            putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, list)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                        return@runOnUiThread
                    } catch (_: Exception) {}
                }
                try {
                    Toast.makeText(
                        this@MainActivity,
                        if (password.isNotBlank()) "Đã sao chép mật khẩu. Chọn mạng $ssid để kết nối." else "Mở cài đặt Wi-Fi...",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            }
            return true
        }

        @JavascriptInterface
        fun openWifiSettings() {
            runOnUiThread {
                try {
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun speak(text: String, lang: String) {
            runOnUiThread {
                if (ttsReady) {
                    speakInternal(text, lang)
                } else {
                    pendingSpeech = text to lang
                }
            }
        }

        @JavascriptInterface
        fun stopSpeak() {
            runOnUiThread {
                tts?.stop()
            }
        }

        @JavascriptInterface
        fun haptic() {
            runOnUiThread {
                webView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
        }

        @JavascriptInterface
        fun closeApp() {
            runOnUiThread {
                finish()
            }
        }
    }
}
