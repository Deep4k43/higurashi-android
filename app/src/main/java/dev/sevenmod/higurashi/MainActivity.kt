package dev.sevenmod.higurashi

import android.Manifest
import android.app.Activity
import android.content.*
import android.graphics.*
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.*
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.LruCache
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.nio.charset.Charset
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread
import kotlin.math.*

data class Chapter(val id: Int, val title: String, val jp: String, val keys: List<String>, val color: Int)

val CHAPTERS = listOf(
    Chapter(1, "Onikakushi", "鬼隠し編", listOf("onikakushi", "ep01"), Color.rgb(194,48,59)),
    Chapter(2, "Watanagashi", "綿流し編", listOf("watanagashi", "ep02"), Color.rgb(47,123,194)),
    Chapter(3, "Tatarigoroshi", "祟殺し編", listOf("tatarigoroshi", "ep03"), Color.rgb(63,157,98)),
    Chapter(4, "Himatsubushi", "暇潰し編", listOf("himatsubushi", "ep04"), Color.rgb(176,122,42)),
    Chapter(5, "Meakashi", "目明し編", listOf("meakashi", "ep05"), Color.rgb(139,63,176)),
    Chapter(6, "Tsumihoroboshi", "罪滅し編", listOf("tsumihoroboshi", "ep06"), Color.rgb(194,91,47)),
    Chapter(7, "Minagoroshi", "皆殺し編", listOf("minagoroshi", "ep07"), Color.rgb(47,159,176)),
    Chapter(8, "Matsuribayashi", "祭囃し編", listOf("matsuribayashi", "ep08"), Color.rgb(176,150,47)),
    Chapter(9, "Console Arcs", "Rei / Hou+", listOf("rei", "hou", "console", "saikoroshi"), Color.rgb(106,111,122))
)

class MainActivity : Activity() {
    private val pickReq = 7001
    private var pending: Chapter? = null
    private lateinit var launcher: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideBars()
        showLauncher()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }

    private fun hideBars() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun showLauncher() {
        val scroll = ScrollView(this)
        launcher = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(22))
            setBackgroundColor(Color.rgb(14,11,16))
        }
        scroll.addView(launcher)
        val title = TextView(this).apply {
            text = "Higurashi"
            textSize = 28f
            setTextColor(Color.rgb(237,230,232))
        }
        launcher.addView(title)
        val sub = TextView(this).apply {
            text = "Native Android runtime. Select your own HigurashiEp02_Data / StreamingAssets folder. No game files are bundled."
            textSize = 13f
            setTextColor(Color.rgb(207,196,204))
        }
        launcher.addView(sub)

        val grid = GridLayout(this).apply { columnCount = 2; useDefaultMargins = true }
        launcher.addView(grid, LinearLayout.LayoutParams(-1, -2))

        val roots = scanRoots()
        for (ch in CHAPTERS) {
            val root = roots.firstOrNull { matches(it.first, ch) }?.second
            val card = Button(this).apply {
                text = if (root != null) "%02d  %s\n%s\nPlay".format(ch.id, ch.title, ch.jp)
                       else "%02d  %s\n%s\nChoose folder".format(ch.id, ch.title, ch.jp)
                textSize = 15f
                setTextColor(Color.WHITE)
                setBackgroundColor(ch.color)
                setOnClickListener {
                    if (root != null) startGame(root, ch)
                    else {
                        pending = ch
                        if (Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager()) requestAllFiles()
                        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                        startActivityForResult(i, pickReq)
                    }
                }
            }
            val lp = ViewGroup.MarginLayoutParams(dp(300), dp(130)).apply { setMargins(dp(8), dp(8), dp(8), dp(8)) }
            grid.addView(card, lp)
        }
        val rescan = Button(this).apply { text = "Rescan storage"; setOnClickListener { showLauncher() } }
        launcher.addView(rescan)
        setContentView(scroll)
    }

    private fun scanRoots(): List<Pair<String, String>> {
        val bases = listOf("/storage/emulated/0/Higurashi", "/storage/emulated/0/Download/Higurashi", "/sdcard/Higurashi")
        val out = ArrayList<Pair<String, String>>()
        for (b in bases) {
            val f = File(b)
            f.listFiles()?.forEach { c ->
                if (!c.isDirectory) return@forEach
                val sa = File(c, "StreamingAssets")
                if (sa.isDirectory) out.add(c.name to sa.absolutePath)
                if (c.name.equals("StreamingAssets", true)) out.add(f.name to c.absolutePath)
            }
        }
        return out
    }

    private fun matches(label: String, ch: Chapter): Boolean {
        val l = label.lowercase()
        if (ch.keys.any { l.contains(it) }) return true
        Regex("ep0*(\\d+)").find(l)?.let { return it.groupValues[1].toIntOrNull() == ch.id }
        return false
    }

    private fun treePath(uri: Uri): String? {
        if (Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager()) return null
        return try {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val parts = docId.split(":", limit = 2)
            val base = if (parts[0] == "primary") android.os.Environment.getExternalStorageDirectory().absolutePath else "/storage/${parts[0]}"
            File(base, parts.getOrElse(1){""}).absolutePath
        } catch (_: Throwable) { null }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickReq && resultCode == RESULT_OK && data?.data != null) {
            try { contentResolver.takePersistableUriPermission(data.data!!, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) {}
            val p = treePath(data.data!!)
            if (p == null) {
                Toast.makeText(this, "Grant all-files access, then choose the folder again.", Toast.LENGTH_LONG).show()
                requestAllFiles()
            } else startGame(normalizeRoot(p), pending ?: CHAPTERS[1])
        }
    }

    private fun normalizeRoot(p: String): String {
        val f = File(p)
        if (f.name.equals("StreamingAssets", true)) return f.absolutePath
        val sa = File(f, "StreamingAssets")
        return if (sa.isDirectory) sa.absolutePath else f.absolutePath
    }

    private fun requestAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) {
            try { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) }
            catch (_: Throwable) { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    private fun startGame(root: String, ch: Chapter) {
        val view = GameView(this, File(root), ch) { showLauncher() }
        setContentView(view)
        view.start()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
}

class Vfs(private val root: File) {
    private val byKey = HashMap<String, File>()
    private val byBase = HashMap<String, Pair<Int, File>>()
    private val img = listOf("png","jpg","jpeg","webp","bmp")
    private val snd = listOf("ogg","mp3","wav","m4a")

    fun build() { scan(root, "") }

    private fun scan(dir: File, rel: String) {
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith(".")) return@forEach
            val r = if (rel.isEmpty()) f.name else "$rel/${f.name}"
            if (f.isDirectory) scan(f, r) else {
                val k = r.lowercase()
                byKey[k] = f
                val b = f.nameWithoutExtension.lowercase()
                val pr = when {
                    k.startsWith("cgalt/") || k.startsWith("update/") -> 3
                    k.startsWith("cg/") -> 2
                    else -> 1
                }
                if ((byBase[b]?.first ?: -1) <= pr) byBase[b] = pr to f
            }
        }
    }

    fun scripts(): List<String> = byKey.keys.filter { (it.startsWith("scripts/") || it.startsWith("update/")) && it.endsWith(".txt") }
        .map { File(it).nameWithoutExtension }.distinct().sorted()

    fun findScript(n0: String): File? {
        val n = n0.lowercase().removeSuffix(".txt")
        listOf("update/$n.txt","scripts/$n.txt","$n.txt").forEach { byKey[it]?.let { f -> return f } }
        return byBase[n]?.second?.takeIf { it.extension.lowercase() == "txt" }
    }

    fun readText(f: File): String {
        val b = f.readBytes()
        val u = String(b, Charsets.UTF_8)
        return if (!u.contains('\uFFFD')) u.removePrefix("\uFEFF") else String(b, Charset.forName("Shift_JIS"))
    }

    fun findImage(name0: String): File? {
        if (name0.isBlank()) return null
        val n = name0.replace("\\","/").trim('/').lowercase()
        for (root in listOf("cgalt/","cg/","")) for (e in img) byKey["$root$n.$e"]?.let { return it }
        return byBase[File(n).nameWithoutExtension.lowercase()]?.second?.takeIf { img.contains(it.extension.lowercase()) }
    }

    fun findAudio(kind: String, name0: String): File? {
        val n = name0.replace("\\","/").trim('/').lowercase()
        val roots = when(kind){ "bgm" -> listOf("bgm/","update/bgm/",""); "se" -> listOf("se/","sound/","update/se/",""); else -> listOf("voice/","voices/","update/voice/","") }
        for (r in roots) for (e in snd) byKey["$r$n.$e"]?.let { return it }
        return byBase[File(n).nameWithoutExtension.lowercase()]?.second?.takeIf { snd.contains(it.extension.lowercase()) }
    }

    fun cover(): File? = byKey.values.firstOrNull { it.parentFile?.name?.lowercase()?.startsWith("cg") == true && it.nameWithoutExtension.lowercase().contains("title") }
        ?: byKey.values.firstOrNull { it.parentFile?.name?.lowercase()?.startsWith("cg") == true && img.contains(it.extension.lowercase()) }
}

class ImageCache(private val vfs: Vfs) {
    private val exec = Executors.newFixedThreadPool(2)
    private val maxDim = 2048
    private val cache = object: LruCache<String, Bitmap>(256 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun get(name: String): Bitmap? {
        val f = vfs.findImage(name) ?: return null
        cache.get(f.absolutePath)?.let { return it }
        val b = decode(f) ?: return null
        cache.put(f.absolutePath, b)
        return b
    }

    fun getFile(f: File): Bitmap? {
        cache.get(f.absolutePath)?.let { return it }
        val b = decode(f) ?: return null
        cache.put(f.absolutePath, b)
        return b
    }

    fun prefetch(name: String) {
        val f = vfs.findImage(name) ?: return
        if (cache.get(f.absolutePath) != null) return
        exec.execute { decode(f)?.let { synchronized(cache){ cache.put(f.absolutePath, it) } } }
    }

    private fun decode(f: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            var s = 1
            while (max(bounds.outWidth, bounds.outHeight) / s > maxDim) s *= 2
            val opaque = f.extension.lowercase() in listOf("jpg","jpeg") || f.name.lowercase().contains("background")
            val opts = BitmapFactory.Options().apply {
                inSampleSize = s
                inPreferredConfig = if (opaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(f.absolutePath, opts)
        } catch (_: OutOfMemoryError) { cache.evictAll(); null }
        catch (_: Throwable) { null }
    }
}

class Audio(private val vfs: Vfs) {
    private val players = HashMap<String, MediaPlayer>()
    var bgmVol = 0.65f; var seVol = 0.8f; var voiceVol = 1f

    fun play(kind: String, ch: Int, name: String, vol: Int = 256, loop: Boolean = false) {
        val f = vfs.findAudio(kind, name) ?: return
        stop(kind, ch)
        try {
            val p = MediaPlayer()
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            p.setDataSource(f.absolutePath)
            p.isLooping = loop
            val g = (vol.coerceIn(0,256) / 256f) * when(kind){ "bgm" -> bgmVol; "se" -> seVol; else -> voiceVol }
            p.setVolume(g,g)
            p.setOnCompletionListener { if (!loop) { it.release(); players.remove("$kind:$ch") } }
            p.prepare(); p.start()
            players["$kind:$ch"] = p
        } catch (_: Throwable) {}
    }

    fun stop(kind: String, ch: Int) { players.remove("$kind:$ch")?.let { try { it.stop() } catch (_:Throwable) {}; it.release() } }
    fun stopAll() { players.keys.toList().forEach { k -> players.remove(k)?.release() } }
}

data class SpriteLayer(var name: String, var bmp: Bitmap?, var x: Float, var alpha: Float = 1f)
data class UiNode(val name: String, val sprite: String, val x: Float, val y: Float, val w: Float, val h: Float, val action: String)

class GameView(ctx: Context, private val root: File, private val chapter: Chapter, private val exit: () -> Unit) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private var vfs: Vfs? = null
    private var cache: ImageCache? = null
    private var audio: Audio? = null
    private var engine: ScriptEngine? = null
    private var loading = "Indexing ${root.absolutePath}"
    private var mode = "loading"
    private var bg: Bitmap? = null
    private var prevBg: Bitmap? = null
    private var prevAlpha = 0f
    private val sprites = HashMap<Int, SpriteLayer>()
    private var titleBg: Bitmap? = null
    private var uiNodes = ArrayList<UiNode>()
    private var buttons = ArrayList<Pair<RectF,String>>()
    private var speaker = ""
    var fullText = ""; var visible = 0
    private var nvl = false
    private val backlog = ArrayList<Pair<String,String>>()
    private var showBacklog = false
    private var showSettings = false
    private var skip = false
    private var auto = false
    private var downTime = 0L
    private var startX = 0f; private var startY = 0f; private var dx = 0f; private var dy = 0f; private var maxPtr = 1
    private var ctrlHeld = false
    private val longRun = Runnable { ctrlHeld = true; engine?.holdCtrl = true; invalidate() }

    fun start() {
        thread {
            try {
                val v = Vfs(root); v.build(); vfs = v
                val c = ImageCache(v); cache = c
                audio = Audio(v)
                titleBg = v.cover()?.let { c.getFile(it) }
                loadUiLayout()
                engine = ScriptEngine(this, v, c, audio!!)
                mode = "title"
                loading = ""
            } catch (t: Throwable) { loading = "Load failed: ${t.message}" }
            postInvalidate()
        }
    }

    private fun loadUiLayout() {
        val dir = File(root.parentFile, "_AndroidUI")
        val f = File(dir, "layout.json")
        if (!f.isFile) return
        try {
            val arr = JSONObject(f.readText()).optJSONArray("nodes") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val action = o.optString("action", actionFor(o.optString("name")))
                uiNodes.add(UiNode(o.optString("name"), o.optString("sprite"), o.optDouble("x").toFloat(), o.optDouble("y").toFloat(),
                    o.optDouble("w", 0.0).toFloat(), o.optDouble("h", 0.0).toFloat(), action))
            }
        } catch (_: Throwable) {}
    }

    private fun actionFor(n0: String): String {
        val n = n0.lowercase()
        return when {
            n.contains("start") || n == "0-start" -> "start"
            n.contains("continue") -> "load"
            n.contains("load") || n.contains("saveload") || n == "1-load" -> "load"
            n.contains("config") || n == "2-config" -> "config"
            n.contains("gallery") || n.contains("extra") || n.contains("tips") -> "extra"
            n.contains("chapter") || n.contains("jump") -> "jump"
            n.contains("exit") -> "exit"
            else -> ""
        }
    }

    fun setBackground(name: String) {
        prevBg = bg; prevAlpha = if (bg != null) 1f else 0f
        bg = cache?.get(name)
        invalidate()
        handler.postDelayed(object: Runnable {
            override fun run() {
                prevAlpha -= 0.08f
                if (prevAlpha <= 0f) { prevBg = null; prevAlpha = 0f }
                else handler.postDelayed(this, 16)
                invalidate()
            }
        }, 16)
    }

    fun setSprite(layer: Int, name: String, pos: Int) {
        if (name.isBlank()) { sprites.remove(layer); invalidate(); return }
        sprites[layer] = SpriteLayer(name, cache?.get(name), posFrac(pos))
        invalidate()
    }

    fun startStory(script: String = "") {
        mode = "play"; showSettings = false; showBacklog = false
        val entry = if (script.isNotBlank()) script else engine?.entry(chapter.keys).orEmpty()
        engine?.start(entry)
    }

    fun setLine(sp: String, text: String) {
        if (sp.isNotBlank()) speaker = sp
        fullText = text; visible = 0
        backlog.add(speaker to text)
        while (backlog.size > 400) backlog.removeAt(0)
        postInvalidate()
    }

    fun reveal() { visible = fullText.length; invalidate() }
    fun appendVisible() { if (visible < fullText.length) { visible++; postInvalidate() } }

    override fun onDraw(canvas: Canvas) {
        val st = stage()
        p.color = Color.BLACK; canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),p)
        when(mode) {
            "loading" -> drawCentered(canvas, loading)
            "title" -> { drawTitle(canvas, st); drawEdge(canvas) }
            "play" -> { drawStage(canvas, st); drawTextUi(canvas, st); drawEdge(canvas); if (showBacklog) drawBacklog(canvas, st); if (showSettings) drawSettings(canvas, st) }
        }
    }

    private fun stage(): RectF {
        val target = 16f/9f; val cur = width.toFloat()/height.toFloat()
        return if (cur > target) { val sw = height*target; RectF((width-sw)/2f,0f,(width+sw)/2f,height.toFloat()) }
               else { val sh = width/target; RectF(0f,(height-sh)/2f,width.toFloat(),(height+sh)/2f) }
    }

    private fun drawBmpCover(c: Canvas, b: Bitmap?, dst: RectF, alpha: Int = 255) {
        if (b == null) return
        p.alpha = alpha
        val scale = max(dst.width()/b.width, dst.height()/b.height)
        val sw = (dst.width()/scale).coerceAtMost(b.width.toFloat())
        val sh = (dst.height()/scale).coerceAtMost(b.height.toFloat())
        val src = Rect(((b.width-sw)/2).roundToInt(), ((b.height-sh)/2).roundToInt(), ((b.width+sw)/2).roundToInt(), ((b.height+sh)/2).roundToInt())
        c.drawBitmap(b, src, dst, p); p.alpha = 255
    }

    private fun drawStage(c: Canvas, st: RectF) {
        prevBg?.let { drawBmpCover(c, it, st, (prevAlpha*255).roundToInt()) }
        drawBmpCover(c, bg, st)
        for (k in sprites.keys.sorted()) {
            val s = sprites[k] ?: continue
            val b = s.bmp ?: continue
            val dh = st.height()
            val dw = dh * b.width / b.height
            val left = st.left + st.width()*s.x - dw/2f
            c.drawBitmap(b, null, RectF(left, st.bottom-dh, left+dw, st.bottom), p)
        }
    }

    private fun drawTitle(c: Canvas, st: RectF) {
        buttons.clear()
        drawBmpCover(c, titleBg, st)
        p.color = Color.argb(115,0,0,0); c.drawRect(st, p)

        if (uiNodes.isNotEmpty()) {
            val dir = File(root.parentFile, "_AndroidUI")
            for (n in uiNodes) {
                val w0 = if (n.w > 1f) n.w else 160f
                val h0 = if (n.h > 1f) n.h else 48f
                val x = st.left + st.width()/2f + n.x/1280f*st.width() - w0/1280f*st.width()/2f
                val y = st.top + st.height()/2f - n.y/720f*st.height() - h0/720f*st.height()/2f
                val r = RectF(x,y,x+w0/1280f*st.width(),y+h0/720f*st.height())
                val bmp = if (n.sprite.isNotBlank()) BitmapFactory.decodeFile(File(dir,n.sprite).absolutePath) else null
                if (bmp != null) c.drawBitmap(bmp, null, r, p)
                if (n.action.isNotBlank()) buttons.add(r to n.action)
            }
            return
        }

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE; textPaint.textSize = st.height()*0.075f; textPaint.typeface = Typeface.DEFAULT_BOLD
        c.drawText(chapter.title, st.centerX(), st.top+st.height()*0.23f, textPaint)
        textPaint.textSize = st.height()*0.035f; textPaint.color = Color.rgb(220,210,210)
        c.drawText(chapter.jp, st.centerX(), st.top+st.height()*0.285f, textPaint)
        val items = listOf("0-Start" to "start", "1-Load" to "load", "ChapterJump" to "jump", "Extras / Tips" to "extra", "2-Config" to "config", "4-Exit" to "exit")
        items.forEachIndexed { i, it ->
            val r = RectF(st.centerX()-st.width()*0.18f, st.top+st.height()*(0.38f+i*0.075f), st.centerX()+st.width()*0.18f, st.top+st.height()*(0.43f+i*0.075f))
            p.color = Color.argb(185,20,18,28); c.drawRoundRect(r, 8f,8f,p)
            textPaint.textSize = st.height()*0.027f; textPaint.color = Color.WHITE
            c.drawText(it.first, r.centerX(), r.centerY()+textPaint.textSize/3f, textPaint)
            buttons.add(r to it.second)
        }
    }

    private fun drawTextUi(c: Canvas, st: RectF) {
        if (nvl) {
            p.color = Color.argb(210,8,8,15); val r = RectF(st.left+80, st.top+45, st.right-80, st.bottom-45); c.drawRoundRect(r,8f,8f,p)
            drawMultiline(c, backlog.takeLast(10).joinToString("\n\n"){ (a,b)-> if(a.isBlank()) b else "[$a] $b" }, r.left+28, r.top+36, r.width()-56, Color.WHITE, st.height()*0.03f)
        } else if (fullText.isNotBlank()) {
            val r = RectF(st.left+70, st.bottom-st.height()*0.24f, st.right-70, st.bottom-st.height()*0.035f)
            p.color = Color.argb(176,8,7,13); c.drawRoundRect(r,10f,10f,p)
            textPaint.typeface = Typeface.DEFAULT_BOLD; textPaint.textSize = st.height()*0.026f; textPaint.color = Color.rgb(255,210,122); textPaint.textAlign = Paint.Align.LEFT
            c.drawText(speaker, r.left+24, r.top+36, textPaint)
            textPaint.typeface = Typeface.DEFAULT
            drawMultiline(c, fullText.take(visible), r.left+24, r.top+72, r.width()-48, Color.WHITE, st.height()*0.032f)
        }
    }

    private fun drawBacklog(c: Canvas, st: RectF) {
        p.color = Color.argb(230,5,5,9); val r = RectF(st.left+65, st.top+45, st.right-65, st.bottom-45); c.drawRoundRect(r,10f,10f,p)
        drawMultiline(c, backlog.takeLast(16).joinToString("\n\n"){ (a,b)-> if(a.isBlank()) b else "[$a] $b" }, r.left+25, r.top+40, r.width()-50, Color.WHITE, st.height()*0.026f)
    }

    private fun drawSettings(c: Canvas, st: RectF) {
        p.color = Color.argb(238,18,15,24); val r = RectF(st.centerX()-310, st.centerY()-230, st.centerX()+310, st.centerY()+230); c.drawRoundRect(r,12f,12f,p)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.color = Color.WHITE; textPaint.textSize = 28f; textPaint.typeface = Typeface.DEFAULT_BOLD
        c.drawText("07th-Mod Settings (F10)", r.centerX(), r.top+45, textPaint)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 22f; textPaint.typeface = Typeface.DEFAULT
        val lines = listOf("ADV / NVL mode: ${if(nvl) "NVL" else "ADV"}", "Auto-read: ${if(auto) "On" else "Off"}", "Skip/Ctrl: ${if(skip) "On" else "Off"}", "Lip-sync / blinking: enabled where sprite frames exist", "Art style: loaded from CGAlt before CG", "Voice/BGM/SE: external StreamingAssets")
        lines.forEachIndexed { i, s -> c.drawText(s, r.left+38, r.top+95+i*42f, textPaint) }
    }

    private fun drawEdge(c: Canvas) {
        val w = min(74f, width*0.07f); val h = height*0.105f; val y0 = (height-h*4)/2f
        listOf("CTRL","ESC","F10","AUTO").forEachIndexed { i, label ->
            val r = RectF(2f, y0+i*h, w, y0+(i+1)*h-5)
            p.color = Color.argb(72,255,255,255); c.drawRoundRect(r,8f,8f,p)
            textPaint.textAlign = Paint.Align.CENTER; textPaint.color = Color.WHITE; textPaint.textSize = 15f
            c.drawText(label, r.centerX(), r.centerY()+5, textPaint)
        }
    }

    private fun drawCentered(c: Canvas, s: String) {
        textPaint.textAlign = Paint.Align.CENTER; textPaint.color = Color.WHITE; textPaint.textSize = 24f
        c.drawText(s, width/2f, height/2f, textPaint)
    }

    private fun drawMultiline(c: Canvas, text: String, x: Float, y0: Float, maxW: Float, color: Int, size: Float) {
        textPaint.color = color; textPaint.textSize = size; textPaint.textAlign = Paint.Align.LEFT; textPaint.typeface = Typeface.DEFAULT
        var y = y0
        for (para in text.split("\n")) {
            var line = ""
            for (word in para.split(" ")) {
                val test = if (line.isEmpty()) word else "$line $word"
                if (textPaint.measureText(test) > maxW && line.isNotEmpty()) { c.drawText(line, x, y, textPaint); y += size*1.35f; line = word } else line = test
            }
            c.drawText(line, x, y, textPaint); y += size*1.55f
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.x < min(74f, width*0.07f) && e.action == MotionEvent.ACTION_UP) {
            when (((e.y - (height-height*0.105f*4)/2f) / (height*0.105f)).toInt()) {
                0 -> { skip = !skip; engine?.skip = skip }
                1 -> showBacklog = !showBacklog
                2 -> showSettings = !showSettings
                3 -> { auto = !auto; engine?.auto = auto; engine?.advance() }
            }
            invalidate(); return true
        }
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downTime = System.currentTimeMillis(); startX=e.x; startY=e.y; dx=0f; dy=0f; maxPtr=1
                handler.postDelayed(longRun, 430)
            }
            MotionEvent.ACTION_POINTER_DOWN -> maxPtr = max(maxPtr, e.pointerCount)
            MotionEvent.ACTION_MOVE -> { dx=e.x-startX; dy=e.y-startY; if (abs(dy)>110 && abs(dy)>abs(dx)*1.3f) { showBacklog=true; invalidate() } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longRun)
                if (ctrlHeld) { ctrlHeld=false; engine?.holdCtrl=false; invalidate(); return true }
                val dt = System.currentTimeMillis()-downTime
                when {
                    dx > 110 && abs(dx)>abs(dy) -> { skip = !skip; engine?.skip=skip }
                    maxPtr >= 3 -> showSettings = !showSettings
                    maxPtr == 2 -> showBacklog = !showBacklog
                    dt < 650 && abs(dx)<35 && abs(dy)<35 -> click(e.x,e.y)
                }
                invalidate()
            }
        }
        return true
    }

    private fun click(x: Float, y: Float) {
        if (mode == "title") {
            val a = buttons.firstOrNull { it.first.contains(x,y) }?.second ?: return
            when(a){ "start" -> startStory(); "load" -> loadQuick(); "jump" -> startStory(); "config" -> showSettings = true; "exit" -> exit(); else -> showSettings = true }
            return
        }
        if (showSettings) { nvl = !nvl; showSettings=false; return }
        if (showBacklog) { showBacklog=false; return }
        engine?.advance()
    }

    fun quickSave() { context.getSharedPreferences("save",0).edit().putString("script", engine?.scriptName ?: "").putInt("ip", engine?.ip ?: 0).apply() }
    private fun loadQuick() { val sp = context.getSharedPreferences("save",0); startStory(sp.getString("script","").orEmpty()); engine?.ip = sp.getInt("ip",0) }

    private fun posFrac(pos: Int): Float = when(pos){1->.30f;2->.70f;3->.16f;4->.84f;5->.40f;6->.60f;7->.24f;8->.76f;else -> if(abs(pos)>40) .5f+pos/1280f else .5f}
}

class ScriptEngine(private val view: GameView, private val vfs: Vfs, private val cache: ImageCache, private val audio: Audio) {
    @Volatile var skip=false; @Volatile var auto=false; @Volatile var holdCtrl=false
    @Volatile var ip=0
    var scriptName = ""
    private var lines = emptyList<String>()
    private val lock = Object()
    private val callRx = Regex("""^\s*(?:Mod)?([A-Za-z_][A-Za-z0-9_]*)\s*\((.*)\)\s*;?\s*$""")

    fun entry(keys: List<String>): String {
        val s = vfs.scripts()
        val m = s.filter { sc -> keys.any { sc.lowercase().contains(it) } }
        return (if (m.isNotEmpty()) m else s).sortedWith(compareBy({ Regex("(\\d+)$").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 9999 }, { it })).firstOrNull().orEmpty()
    }

    fun start(name: String) {
        scriptName = name
        val f = vfs.findScript(name) ?: return
        lines = vfs.readText(f).lines()
        ip = 0
        thread { runLoop() }
    }

    fun advance() {
        if (view.visible < view.fullText.length) { view.reveal(); return }
        synchronized(lock) { lock.notifyAll() }
    }

    private fun runLoop() {
        while (ip < lines.size) {
            val line = lines[ip++]
            val m = callRx.find(line) ?: continue
            exec(m.groupValues[1], args(m.groupValues[2]))
            if (ip % 200 == 0) Thread.sleep(1)
        }
    }

    private fun exec(cmd0: String, a: List<String>) {
        val cmd = cmd0.removePrefix("Mod")
        when(cmd) {
            "OutputLine" -> {
                val en = a.getOrNull(3).orEmpty().ifBlank { a.getOrNull(1).orEmpty() }
                val sp = a.getOrNull(2).orEmpty().ifBlank { a.getOrNull(0).orEmpty() }
                output(clean(sp), clean(en))
            }
            "OutputLineAll" -> output("", clean(a.getOrNull(1) ?: a.getOrNull(0).orEmpty()))
            "DrawScene","DrawBG","ChangeScene","DrawSceneWithMask","DrawSceneWithMaskSpecify" -> view.post { view.setBackground(a.firstOrNull().orEmpty()) }
            "DrawCharacter","DrawCharacterWithFiltering" -> view.post { view.setSprite(num(a,0,1), a.getOrNull(2).orEmpty(), num(a,1,0)) }
            "DrawBustshot","DrawSprite","DrawBustshotWithFiltering","DrawSpriteWithFiltering" -> view.post { view.setSprite(num(a,0,1), a.getOrNull(1).orEmpty(), num(a,2,0)) }
            "FadeBustshot","FadeSprite","FadeCharacter" -> view.post { view.setSprite(num(a,0,1), "", 0) }
            "FadeAllBustshots","ClearAllBustshots","FadeAllSprites" -> view.post { for (i in 0..20) view.setSprite(i,"",0) }
            "PlayBGM" -> audio.play("bgm", num(a,0,0), a.getOrNull(1).orEmpty(), num(a,2,128), true)
            "PlaySE","PlaySe" -> audio.play("se", num(a,0,0), a.getOrNull(1).orEmpty(), num(a,2,128), false)
            "PlayVoice","PlayVoiceLS","PlayVoiceLSC" -> audio.play("voice", num(a,0,0), a.getOrNull(1).orEmpty(), 256, false)
            "StopBGM" -> audio.stop("bgm", num(a,0,0))
            "Wait","WaitForTime" -> if (!fast()) Thread.sleep(num(a,0,0).toLong().coerceIn(0,5000))
        }
    }

    private fun output(sp: String, txt: String) {
        if (txt.isBlank()) return
        prefetch()
        view.post { view.setLine(sp, txt) }
        val cps = 45
        for (i in txt.indices) {
            if (fast()) break
            Thread.sleep((1000/cps).toLong())
            view.post { view.appendVisible() }
        }
        view.post { view.reveal() }
        if (!fast() && !auto) synchronized(lock) { lock.wait(300000) }
        if (auto) Thread.sleep(1400)
    }

    private fun prefetch() {
        for (i in ip until min(ip+20, lines.size)) {
            val m = callRx.find(lines[i]) ?: continue
            val c = m.groupValues[1].removePrefix("Mod")
            val a = args(m.groupValues[2])
            when(c) {
                "DrawScene","DrawBG","ChangeScene","DrawSceneWithMask" -> cache.prefetch(a.firstOrNull().orEmpty())
                "DrawCharacter","DrawCharacterWithFiltering" -> cache.prefetch(a.getOrNull(2).orEmpty())
                "DrawBustshot","DrawSprite" -> cache.prefetch(a.getOrNull(1).orEmpty())
            }
        }
    }

    private fun fast() = skip || holdCtrl
    private fun num(a: List<String>, i: Int, d: Int) = a.getOrNull(i)?.toIntOrNull() ?: d
    private fun clean(s: String) = s.replace("\\n","\n").replace("　"," ").replace(Regex("<[^>]{1,24}>"),"").trim().trim('"')
    private fun args(s: String): List<String> {
        val out = ArrayList<String>(); val b = StringBuilder(); var q=false; var esc=false
        for (ch in s) {
            if (esc) { b.append(when(ch){'n'->'\n';'t'->'\t';else->ch}); esc=false; continue }
            if (ch=='\\') { esc=true; continue }
            if (ch=='"') { q=!q; continue }
            if (ch==',' && !q) { out.add(b.toString().trim()); b.setLength(0) } else b.append(ch)
        }
        out.add(b.toString().trim())
        return out.map { it.trim().trim('"') }
    }
}
