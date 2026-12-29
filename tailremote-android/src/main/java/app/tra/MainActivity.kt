package app.tra

import android.app.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.content.*
import android.net.Uri
import android.net.nsd.*
import android.os.*
import android.view.*
import android.webkit.*
import android.widget.*
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class MainActivity : Activity() {
    private val pcs by lazy { getSharedPreferences("pcs", 0) }
    private val state by lazy { getSharedPreferences("state", 0) }
    private val found = mutableMapOf<String, String>() // name -> url
    private var web: WebView? = null
    private val net = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val udp by lazy { DatagramSocket() }
    private var upload: ValueCallback<Array<Uri>>? = null
    private var listener: NsdManager.DiscoveryListener? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        showList()
        if (!shared(intent)) state.getString("last", null)?.let(::connect)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); shared(i) }
    private fun shared(i: Intent): Boolean {
        val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return false
        add(t); return true
    }

    private fun normalize(raw: String): Uri? {
        var s = Regex("(?i)https?://\\S+").find(raw)?.value ?: raw.trim()
        if (s.isEmpty() || s.contains(' ')) return null
        if (!s.contains("://")) s = when {
            s.endsWith(".ts.net") -> "https://$s:7443"
            s.contains(".ts.net") -> "https://$s"
            else -> "http://$s"
        }
        return Uri.parse(s).normalizeScheme().takeIf { !it.host.isNullOrEmpty() }
    }
    private fun add(raw: String, name: String? = null) {
        val u = normalize(raw) ?: return toast("Địa chỉ không hợp lệ")
        val key = u.authority!!.lowercase()
        val label = name ?: pcs.getString(key, null)?.substringBefore('\n') ?: u.host!!
        pcs.edit().putString(key, "$label\n$u").apply()
        connect(u.toString())
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showList() {
        web?.destroy(); web = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = 0
        val bg = 0xFF0F1A2E.toInt(); val card = 0xFF1B2A47.toInt(); val amber = 0xFFFFB020.toInt()
        val ink = 0xFFEAF1FF.toInt(); val muted = 0xFF8FA3C7.toInt()
        window.statusBarColor = bg; window.navigationBarColor = bg
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(24)) }
        fun label(s: CharSequence, size: Float, color: Int) = TextView(this).also {
            it.text = s; it.textSize = size; it.setTextColor(color)
            box.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
        fun tile(s: CharSequence, fill: Int = card, color: Int = ink, click: () -> Unit) = label(s, 17f, color).apply {
            setPadding(dp(18), dp(16), dp(18), dp(16))
            val shape = GradientDrawable().apply { setColor(fill); cornerRadius = dp(18).toFloat() }
            background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, null)
            setOnClickListener { click() }
        }
        fun two(a: String, b: String) = SpannableString("$a\n$b").apply {
            setSpan(RelativeSizeSpan(.78f), a.length, length, 0)
            setSpan(ForegroundColorSpan(muted), a.length, length, 0)
        }
        label("TailRemote", 32f, ink).typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        label("Chọn máy tính để điều khiển", 15f, muted)
        tile("Quét mã QR trên PC", amber, bg) {
            GmsBarcodeScanning.getClient(this).startScan()
                .addOnSuccessListener { it.rawValue?.let { v -> add(v) } }
                .addOnFailureListener { toast("Không quét được: ${it.message}") }
        }.gravity = Gravity.CENTER
        tile("Nhập hoặc dán địa chỉ") {
            val name = EditText(this).apply { hint = "Tên PC (tuỳ chọn)" }
            val url = EditText(this).apply { hint = "máy.tailnet.ts.net hoặc http://IP:cổng/..." }
            val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(name); addView(url) }
            AlertDialog.Builder(this).setTitle("Thêm PC").setView(v)
                .setPositiveButton("Kết nối") { _, _ -> add(url.text.toString(), name.text.toString().ifBlank { null }) }.show()
        }.gravity = Gravity.CENTER
        label(if (pcs.all.isEmpty()) "Chưa có máy nào. Mở TailRemote trên PC rồi quét mã QR." else "Máy đã lưu (nhấn giữ để xoá)", 14f, muted)
        pcs.all.forEach { (key, value) ->
            val (name, url) = value.toString().split('\n', limit = 2)
            tile(two(name, key)) { connect(url) }.setOnLongClickListener {
                AlertDialog.Builder(this).setMessage("Xoá $name?")
                    .setPositiveButton("Xoá") { _, _ -> pcs.edit().remove(key).apply(); showList() }.show(); true
            }
        }
        if (found.isNotEmpty()) label("Tìm thấy trong mạng LAN", 14f, muted)
        found.forEach { (name, url) ->
            tile(two(name, Uri.parse(url).authority ?: url)) {
                val saved = pcs.getString(Uri.parse(url).authority!!.lowercase(), null)
                if (saved != null) connect(saved.substringAfter('\n')) else add(url, name)
            }
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(bg); isFillViewport = true; addView(box) })
    }

    private fun connect(url: String) {
        state.edit().putString("last", url).apply()
        val home = Uri.parse(url).host
        val w = WebView(this)
        web?.destroy(); web = w
        w.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; mediaPlaybackRequiresUserGesture = false }
        w.addJavascriptInterface(object {
            @JavascriptInterface fun send(state: String) {
                val host = home ?: return
                net.execute { runCatching {
                    val d = state.toByteArray()
                    udp.send(DatagramPacket(d, d.size, InetAddress.getByName(host), 39777))
                } }
            }
        }, "TailPad")
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, u: String) {
                v.evaluateJavascript(assets.open("pad.js").bufferedReader().use { it.readText() }, null)
            }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                if (r.url.host == home) return false
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
                return true
            }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                if (r.isForMainFrame) toast("Không kết nối được. Kiểm tra PC, Tailscale/Wi-Fi. (${e.description})")
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                upload?.onReceiveValue(null); upload = cb
                startActivityForResult(p.createIntent().putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 1)
                return true
            }
        }
        w.setDownloadListener { link, ua, disposition, mime, _ ->
            runCatching {
                val file = URLUtil.guessFileName(link, disposition, mime)
                val req = DownloadManager.Request(Uri.parse(link))
                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(link) ?: "")
                    .addRequestHeader("User-Agent", ua)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, file)
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                toast("Đang tải $file")
            }.onFailure { toast("Không tải được file") }
        }
        setContentView(w)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        immersive()
        w.loadUrl(url)
    }

    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f && web != null) immersive() }
    @Deprecated("") override fun onBackPressed() {
        if (web != null) { state.edit().remove("last").apply(); showList() } else super.onBackPressed()
    }
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val clip = data?.clipData
        upload?.onReceiveValue(if (res == RESULT_OK && clip != null) Array(clip.itemCount) { clip.getItemAt(it).uri }
            else WebChromeClient.FileChooserParams.parseResult(res, data))
        upload = null
    }

    override fun onResume() {
        super.onResume()
        val nsd = getSystemService(NSD_SERVICE) as NsdManager
        listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(s: NsdServiceInfo) {
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, e: Int) {}
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        fun attr(k: String) = i.attributes[k]?.let { String(it) }
                        val url = if (attr("scheme") == "http") "http://${i.host.hostAddress}:${i.port}" else attr("url") ?: return
                        runOnUiThread { found[i.serviceName] = url; if (web == null) showList() }
                    }
                })
            }
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
        }
        nsd.discoverServices("_tailremote._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
    }
    override fun onPause() {
        super.onPause()
        listener?.let { runCatching { (getSystemService(NSD_SERVICE) as NsdManager).stopServiceDiscovery(it) } }
        listener = null
        CookieManager.getInstance().flush()
    }
}
