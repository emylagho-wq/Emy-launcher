package com.aku.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

// Browser dalam panel kanan. Halaman mula ialah senarai laman video ikut abjad.
@SuppressLint("ViewConstructor", "SetJavaScriptEnabled")
class Pelayar(private val act: Activity, private val u: Float) : LinearLayout(act) {

    var bilaBesar: () -> Unit = {}
    var bilaVideo: (View?) -> Unit = {}

    private val simpanan = act.getSharedPreferences("pelayar", Context.MODE_PRIVATE)
    private val bar = LinearLayout(act)
    private val alamat = EditText(act)
    private val butang = ArrayList<Pair<ImageView, Ikon>>()
    private val web = WebView(act)
    private var diMula = false
    private var mulaBaru = false
    private var tutupVideo: WebChromeClient.CustomViewCallback? = null

    private fun px(v: Float) = (v * u).toInt()

    init {
        orientation = VERTICAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(10f), px(4f), px(10f), px(8f))
        tambah(Ikon.BESAR) { bilaBesar() }
        tambah(Ikon.UNDUR) { if (web.canGoBack()) web.goBack() else mula() }
        tambah(Ikon.MAJU) { if (web.canGoForward()) web.goForward() }
        alamat.apply {
            setSingleLine()
            hint = "Cari atau taip alamat"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 15f * u)
            setPadding(px(16f), 0, px(16f), 0)
            setSelectAllOnFocus(true)
            ellipsize = TextUtils.TruncateAt.END
            setOnEditorActionListener { _, a, e ->
                if (a == EditorInfo.IME_ACTION_GO || e?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    if (e == null || e.action == KeyEvent.ACTION_DOWN) pergi(text.toString())
                    true
                } else false
            }
        }
        bar.addView(alamat, LayoutParams(0, px(38f), 1f).apply { leftMargin = px(6f); rightMargin = px(6f) })
        tambah(Ikon.MUAT) { if (diMula) mula() else web.reload() }
        tambah(Ikon.BINTANG) { simpanLaman() }
        tambah(Ikon.RUMAH) { mula() }
        addView(bar, LayoutParams(-1, px(52f)))
        addView(web, LayoutParams(-1, 0, 1f))

        web.setBackgroundColor(0xFF23232E.toInt())
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            // sesetengah laman menolak WebView; buang penandanya
            userAgentString = userAgentString?.replace("; wv", "")
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val l = r.url
                // pautan emy:// hanya diterima dari halaman mula kita sendiri
                if (l.scheme == "emy") {
                    if (diMula) arahan(l)
                    return true
                }
                return l.scheme != "http" && l.scheme != "https"
            }

            override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                diMula = mulaBaru || url == null || url == LAMAN_MULA || url == "about:blank"
                mulaBaru = false
                if (!alamat.hasFocus()) alamat.setText(if (diMula) "" else url)
            }

            override fun doUpdateVisitedHistory(v: WebView, url: String?, reload: Boolean) {
                if (!diMula && !alamat.hasFocus()) alamat.setText(url)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(v: View, cb: CustomViewCallback) {
                tutupVideo = cb
                bilaVideo(v)
            }

            override fun onHideCustomView() {
                tutupVideo = null
                bilaVideo(null)
            }

            // hanya benarkan video berlesen (DRM); kamera dan mikrofon ditolak
            override fun onPermissionRequest(r: PermissionRequest) {
                val drm = r.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                if (drm.isNotEmpty()) r.grant(drm.toTypedArray()) else r.deny()
            }
        }
        segar()
    }

    private fun tambah(i: Ikon, b: () -> Unit) {
        val v = ImageView(act)
        v.setPadding(px(9f), px(9f), px(9f), px(9f))
        v.setOnClickListener { b() }
        butang.add(v to i)
        bar.addView(v, LayoutParams(px(40f), px(40f)))
    }

    fun segar() {
        setBackgroundColor(Tema.latar)
        for ((v, i) in butang) v.setImageDrawable(IkonLukis(i, Tema.pudar))
        alamat.setTextColor(Tema.teks)
        alamat.setHintTextColor(Tema.pudar)
        alamat.background = GradientDrawable().apply { setColor(Tema.kad); cornerRadius = 6f * u; setStroke(1, Tema.garis) }
    }

    fun pergi(s: String) {
        val t = s.trim()
        if (t.isEmpty()) return
        alamat.clearFocus()
        (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
        val l = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> "https://www.google.com/search?q=" + Uri.encode(t)
        }
        diMula = false
        alamat.setText(l)
        web.loadUrl(l)
    }

    // true kalau butang back sudah digunakan
    fun undur(): Boolean {
        val cb = tutupVideo
        if (cb != null) {
            cb.onCustomViewHidden()
            tutupVideo = null
            bilaVideo(null)
            return true
        }
        if (diMula) return false
        if (web.canGoBack()) web.goBack() else mula()
        return true
    }

    fun rehat() = web.onPause()
    fun sambung() = web.onResume()
    fun musnah() = web.destroy()

    // ===== Halaman mula =====

    private fun arahan(l: Uri) {
        when (l.host) {
            "padam" -> {
                val i = l.getQueryParameter("i")?.toIntOrNull() ?: return
                val a = sendiri()
                if (i in 0 until a.length()) a.remove(i)
                simpanan.edit().putString("laman", a.toString()).apply()
                mula()
            }
            "tambah" -> {
                alamat.requestFocus()
                (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(alamat, 0)
                Toast.makeText(act, "Buka laman, kemudian tekan bintang untuk simpan", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun sendiri(): JSONArray =
        runCatching { JSONArray(simpanan.getString("laman", "[]")) }.getOrDefault(JSONArray())

    private fun simpanLaman() {
        val l = web.url
        if (diMula || l == null) {
            Toast.makeText(act, "Buka satu laman dulu", Toast.LENGTH_SHORT).show()
            return
        }
        val a = sendiri()
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("u") == l) {
            Toast.makeText(act, "Sudah ada dalam senarai", Toast.LENGTH_SHORT).show()
            return
        }
        val nama = web.title?.takeIf { it.isNotBlank() } ?: Uri.parse(l).host ?: l
        a.put(JSONObject().put("n", nama.take(40)).put("u", l))
        simpanan.edit().putString("laman", a.toString()).apply()
        Toast.makeText(act, "Disimpan di halaman mula", Toast.LENGTH_SHORT).show()
    }

    fun mula() {
        diMula = true
        mulaBaru = true
        alamat.setText("")
        web.loadDataWithBaseURL(LAMAN_MULA, halaman(sendiri()), "text/html", "utf-8", null)
    }

    companion object {
        const val LAMAN_MULA = "https://mula.invalid/"

        // nama, alamat, latar, warna tulisan, tulisan dalam jubin
        private val LAMAN = arrayOf(
            arrayOf("Apple TV", "https://tv.apple.com", "#111", "#fff", "tv"),
            arrayOf("Astro GO", "https://astrogo.astro.com.my", "#e6007e", "#fff", "astro"),
            arrayOf("CoupangPlay", "https://www.coupangplay.com", "#fff", "#0095e8", "coupang"),
            arrayOf("Crave", "https://www.crave.ca", "#0a2a6e", "#19b5fe", "CRAVE"),
            arrayOf("Crunchyroll", "https://www.crunchyroll.com", "#f47521", "#fff", "crunchy"),
            arrayOf("Curiosity Stream", "https://curiositystream.com", "#2b2b30", "#ffb000", "Curiosity"),
            arrayOf("Disney+", "https://www.disneyplus.com", "#0b2a8a", "#fff", "Disney+"),
            arrayOf("Fubo", "https://www.fubo.tv", "#e8210c", "#fff", "fubo"),
            arrayOf("HBO Max", "https://www.hbomax.com", "linear-gradient(#5a1fc0,#22085a)", "#fff", "HBO max"),
            arrayOf("Hulu", "https://www.hulu.com", "#07161a", "#1ce783", "hulu"),
            arrayOf("iQIYI", "https://www.iq.com", "#0b0f0d", "#00dc5a", "iQIYI"),
            arrayOf("Netflix", "https://www.netflix.com", "#000", "#e50914", "N"),
            arrayOf("Paramount+", "https://www.paramountplus.com", "#0064ff", "#fff", "P+"),
            arrayOf("Peacock", "https://www.peacocktv.com", "#111", "#ffd400", "P"),
            arrayOf("Plex", "https://app.plex.tv", "#1f2326", "#e5a00d", "plex"),
            arrayOf("Prime Video", "https://www.primevideo.com", "#1399ff", "#fff", "prime video"),
            arrayOf("Reddit", "https://www.reddit.com", "#ff4500", "#fff", "reddit"),
            arrayOf("RTM Klik", "https://rtmklik.rtm.gov.my", "#0c4da2", "#fff", "RTM"),
            arrayOf("Sling", "https://www.sling.com", "#0a3fd0", "#fff", "sling"),
            arrayOf("sooka", "https://sooka.my", "#ff3d6e", "#fff", "sooka"),
            arrayOf("TikTok", "https://www.tiktok.com", "#000", "#fff", "TikTok"),
            arrayOf("Tonton", "https://www.tonton.com.my", "#f36f21", "#fff", "tonton"),
            arrayOf("Twitch", "https://www.twitch.tv", "#9146ff", "#fff", "twitch"),
            arrayOf("Viu", "https://www.viu.com", "#ffbf00", "#111", "viu"),
            arrayOf("WeTV", "https://wetv.vip", "#12131a", "#ff6a00", "WeTV"),
            arrayOf("YouTube", "https://www.youtube.com", "#fff", "#ff0033", "▶")
        )

        fun halaman(sendiri: JSONArray): String {
            fun e(s: String) = TextUtils.htmlEncode(s)
            val b = StringBuilder(
                """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;background:#23232e;color:#eee;font:13px sans-serif}
header{position:sticky;top:0;background:#1b1b25;padding:12px 16px;font-weight:700;font-size:14px;display:flex;gap:16px;z-index:2}
header b{flex:1}header a{color:#5b9dff;text-decoration:none;font-weight:400}
h3{margin:14px 16px 6px;font-size:14px}
.r{display:flex;flex-wrap:wrap;gap:12px;padding:0 16px}
.r>div{position:relative}
.r a.j{display:block;width:84px;text-align:center;color:#ddd;text-decoration:none;font-size:11px}
.j span{display:flex;align-items:center;justify-content:center;width:84px;height:84px;border-radius:12px;font-weight:800;margin-bottom:5px;line-height:1;overflow:hidden}
.x{display:none;position:absolute;top:-6px;right:-6px;width:28px;height:28px;line-height:28px;border-radius:14px;background:#e31937;color:#fff;text-align:center;text-decoration:none;font-weight:700}
.u .x{display:block}footer{height:30px}</style></head><body>
<header><b>Fullscreen</b><a href="emy://tambah">Add</a><a href="#" onclick="document.body.classList.toggle('u');return false">Edit</a></header>"""
            )
            fun jubin(n: String, l: String, lt: String, w: String, t: String, x: String) {
                val s = if (t.length <= 2) 40 else if (t.length <= 4) 24 else if (t.length == 5) 21 else if (t.length <= 7) 18 else 15
                b.append("<div><a class=j href=\"${e(l)}\"><span style=\"background:$lt;color:$w;font-size:${s}px\">${e(t)}</span>${e(n)}</a>$x</div>")
            }
            if (sendiri.length() > 0) {
                b.append("<h3>★</h3><div class=r>")
                for (i in 0 until sendiri.length()) {
                    val o = sendiri.getJSONObject(i)
                    val n = o.optString("n")
                    jubin(n, o.optString("u"), "#3a3a4a", "#fff", n.take(1).uppercase(), "<a class=x href=\"emy://padam?i=$i\">×</a>")
                }
                b.append("</div>")
            }
            for ((h, s) in LAMAN.groupBy { it[0].first().uppercaseChar() }) {
                b.append("<h3>$h</h3><div class=r>")
                for (a in s) jubin(a[0], a[1], a[2], a[3], a[4], "")
                b.append("</div>")
            }
            return b.append("<footer></footer></body></html>").toString()
        }
    }
}
