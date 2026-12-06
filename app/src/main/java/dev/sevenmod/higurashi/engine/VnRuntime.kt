package dev.sevenmod.higurashi.engine

import dev.sevenmod.higurashi.data.AppSettings
import dev.sevenmod.higurashi.data.ChapterDef
import dev.sevenmod.higurashi.io.GameVfs
import dev.sevenmod.higurashi.save.SaveSnapshot
import dev.sevenmod.higurashi.save.SavedFrame
import dev.sevenmod.higurashi.save.SavedSprite
import dev.sevenmod.higurashi.script.Expr
import dev.sevenmod.higurashi.script.Ins
import dev.sevenmod.higurashi.script.Parser
import dev.sevenmod.higurashi.script.Program
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

class Frame(val script: String, val program: Program, var ip: Int)

class VnRuntime(
    private val vfs: GameVfs,
    val state: VnState,
    private val audio: AudioEngine,
    private val images: ImageCache,
    private val scope: CoroutineScope,
    private val settingsProvider: () -> AppSettings,
    private val onFinished: () -> Unit
) {
    private val stack = ArrayList<Frame>()
    private val programs = HashMap<String, Program>()
    private val globals = HashMap<String, Int>()
    private val locals = HashMap<String, Int>()
    private var clickGate: CompletableDeferred<Unit>? = null
    private var pendingChoices = ArrayList<Pair<String, String>>()
    private var choiceGate: CompletableDeferred<String>? = null
    private var lastVoice: String = ""
    var running = false
        private set

    private val settings get() = settingsProvider()

    companion object {
        private const val PRELOAD_WINDOW = 20
        private val LINE_MODES = mapOf(
            "Line_Normal" to 0, "Line_Continue" to 1,
            "Line_ContinueAfterTyping" to 2, "Line_WaitForInput" to 3
        )

        /** Best guess at the first script of a chapter. */
        fun entryScript(vfs: GameVfs, chapter: ChapterDef): String {
            val scripts = vfs.listScripts()
            if (scripts.isEmpty()) return ""
            val kw = chapter.keywords
            val matching = scripts.filter { s -> kw.any { s.startsWith(it) } }
            val pool = if (matching.isNotEmpty()) matching else scripts
            val numbered = pool.mapNotNull { s ->
                Regex("(\\d+)$").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { it to s }
            }.sortedBy { it.first }
            return numbered.firstOrNull()?.second ?: pool.first()
        }
    }

    // ---- program loading --------------------------------------------------

    private fun programFor(name: String): Program? {
        val key = name.lowercase().removeSuffix(".txt")
        programs[key]?.let { return it }
        val fileKey = vfs.findScript(key) ?: return null
        val src = vfs.readText(fileKey) ?: return null
        val prog = Parser.compile(src)
        if (programs.size > 6) programs.clear()
        programs[key] = prog
        return prog
    }

    fun start(scriptName: String) {
        stack.clear()
        val prog = programFor(scriptName) ?: run {
            state.status = "Script not found: $scriptName"
            return
        }
        state.currentScript = scriptName
        stack.add(Frame(scriptName, prog, prog.entryPoint()))
    }

    fun jumpToScript(scriptName: String) {
        val prog = programFor(scriptName) ?: return
        stack.clear()
        locals.clear()
        state.clearVisuals()
        state.currentScript = scriptName
        stack.add(Frame(scriptName, prog, prog.entryPoint()))
        releaseGates()
    }

    // ---- main loop --------------------------------------------------------

    suspend fun run() {
        running = true
        var guard = 0L
        while (running && stack.isNotEmpty()) {
            val f = stack[stack.size - 1]
            if (f.ip < 0 || f.ip >= f.program.ins.size) {
                stack.removeAt(stack.size - 1)
                continue
            }
            val ins = f.program.ins[f.ip]
            f.ip++
            try {
                exec(ins, f)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                state.status = "Skipped a command: ${t.javaClass.simpleName}"
            }
            if (++guard % 4000L == 0L) delay(1)
        }
        running = false
        state.finished = true
        withContext(Dispatchers.Main) { onFinished() }
    }

    fun stop() {
        running = false
        releaseGates()
    }

    private var lastPreloadIp = -1

    /** Warm scene and sprite images used by the next few script instructions. */
    private fun preloadAhead() {
        val frame = stack.lastOrNull() ?: return
        if (frame.ip == lastPreloadIp) return
        lastPreloadIp = frame.ip

        val end = minOf(frame.program.ins.size, frame.ip + PRELOAD_WINDOW)
        val upcoming = ArrayList<String>()
        for (index in frame.ip until end) {
            val call = frame.program.ins[index] as? Ins.Call ?: continue
            val name = call.name.removePrefix("Mod")
            val argIndex = when (name) {
                "DrawScene", "DrawBG", "ChangeScene",
                "DrawSceneWithMask", "DrawSceneWithMaskSpecify" -> 0
                "DrawCharacter", "DrawCharacterWithFiltering" -> 2
                "DrawBustshot", "DrawBustshotWithFiltering",
                "DrawSprite", "DrawSpriteWithFiltering" -> 1
                else -> continue
            }
            (call.args.getOrNull(argIndex) as? Expr.Str)?.v
                ?.takeIf(String::isNotBlank)
                ?.let(upcoming::add)
        }

        if (upcoming.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                upcoming.distinct().forEach(images::prefetch)
            }
        }
    }

    private fun releaseGates() {
        clickGate?.complete(Unit)
        clickGate = null
        choiceGate?.complete("")
        choiceGate = null
    }

    private suspend fun exec(ins: Ins, f: Frame) {
        when (ins) {
            is Ins.Marker -> {}
            is Ins.EndBlock -> {}
            is Ins.Ret -> { if (stack.isNotEmpty()) stack.removeAt(stack.size - 1) }
            is Ins.Goto -> f.ip = ins.target
            is Ins.JumpIfFalse -> if (eval(ins.cond) == 0) f.ip = ins.target
            is Ins.Assign -> setFlag(ins.name, eval(ins.value))
            is Ins.Call -> command(ins.name, ins.args)
        }
    }

    // ---- input ------------------------------------------------------------

    fun advance() {
        if (state.visibleChars < state.text.length) {
            state.visibleChars = state.text.length
            return
        }
        clickGate?.complete(Unit)
        clickGate = null
    }

    fun chooseOption(target: String) {
        state.choices = emptyList()
        choiceGate?.complete(target)
        choiceGate = null
    }

    private val fastForward: Boolean
        get() = state.skipMode || state.holdFastForward

    private suspend fun waitClick() {
        preloadAhead()
        if (fastForward) { delay(12); return }
        state.waitingForClick = true
        val gate = CompletableDeferred<Unit>()
        clickGate = gate
        if (state.autoMode) {
            scope.launch {
                val extra = settings.autoDelayMs + state.text.length * 12L
                delay(extra)
                if (state.autoMode) gate.complete(Unit)
            }
        }
        gate.await()
        state.waitingForClick = false
    }

    private suspend fun typeOut(line: String) {
        state.text = line
        state.visibleChars = 0
        if (fastForward) { state.visibleChars = line.length; return }
        val cps = settings.textSpeedCps.coerceIn(5, 400)
        val stepMs = (1000f / cps).toLong().coerceAtLeast(4L)
        var shown = 0
        while (shown < line.length) {
            if (fastForward || state.visibleChars >= line.length) { state.visibleChars = line.length; return }
            shown++
            state.visibleChars = shown
            delay(stepMs)
        }
    }

    // ---- flags and expressions -------------------------------------------

    private fun setFlag(name: String, value: Int) {
        if (name.startsWith("L", true) && locals.containsKey(name)) locals[name] = value else globals[name] = value
    }

    private fun flagValue(name: String): Int {
        LINE_MODES[name]?.let { return it }
        if (name.equals("TRUE", true)) return 1
        if (name.equals("FALSE", true) || name.equals("NULL", true)) return 0
        return globals[name] ?: locals[name] ?: 0
    }

    private fun eval(e: Expr): Int = when (e) {
        is Expr.Num -> e.v
        is Expr.Str -> if (e.v.isEmpty()) 0 else 1
        is Expr.Id -> flagValue(e.name)
        is Expr.Un -> when (e.op) {
            "-" -> -eval(e.e)
            "!" -> if (eval(e.e) == 0) 1 else 0
            else -> eval(e.e)
        }
        is Expr.Bin -> {
            val l = eval(e.l)
            when (e.op) {
                "&&" -> if (l != 0 && eval(e.r) != 0) 1 else 0
                "||" -> if (l != 0 || eval(e.r) != 0) 1 else 0
                else -> {
                    val r = eval(e.r)
                    when (e.op) {
                        "+" -> l + r
                        "-" -> l - r
                        "*" -> l * r
                        "/" -> if (r == 0) 0 else l / r
                        "%" -> if (r == 0) 0 else l % r
                        "==" -> if (l == r) 1 else 0
                        "!=" -> if (l != r) 1 else 0
                        "<" -> if (l < r) 1 else 0
                        ">" -> if (l > r) 1 else 0
                        "<=" -> if (l <= r) 1 else 0
                        ">=" -> if (l >= r) 1 else 0
                        else -> 0
                    }
                }
            }
        }
        is Expr.Fn -> when (e.name) {
            "GetGlobalFlag", "GetLocalFlag", "GetFlag", "GetFlagValue" ->
                flagValue(str(e.args.getOrNull(0)))
            "Random", "GetRandomNumber" -> {
                val max = e.args.getOrNull(0)?.let { eval(it) } ?: 1
                if (max <= 0) 0 else Random.nextInt(max)
            }
            "IsLanguageEnglish" -> if (settings.english) 1 else 0
            else -> 0
        }
    }

    private fun str(e: Expr?): String = when (e) {
        null -> ""
        is Expr.Str -> e.v
        is Expr.Id -> if (e.name.equals("NULL", true)) "" else e.name
        is Expr.Num -> e.v.toString()
        else -> ""
    }

    private fun num(args: List<Expr>, i: Int, def: Int = 0): Int =
        args.getOrNull(i)?.let { eval(it) } ?: def

    /** Mod sprite slots are preset positions, not pixels. This maps them to screen fractions. */
    private fun positionFraction(raw: Int): Float {
        val spread = settings.spriteSpread
        val base = when {
            abs(raw) > 40 -> 0.5f + (raw / 1280f)
            else -> when (raw) {
                0 -> 0.5f
                1 -> 0.30f
                2 -> 0.70f
                3 -> 0.16f
                4 -> 0.84f
                5 -> 0.40f
                6 -> 0.60f
                7 -> 0.24f
                8 -> 0.76f
                else -> 0.5f
            }
        }
        return 0.5f + (base - 0.5f) * spread
    }

    private fun fadeLayer(layer: Int, target: Float, ms: Int) {
        val sprite = state.sprites[layer] ?: return
        if (ms <= 16) {
            sprite.alpha = target
            if (target <= 0f) state.sprites.remove(layer)
            return
        }
        scope.launch {
            val steps = (ms / 16).coerceIn(1, 240)
            val from = sprite.alpha
            for (s in 1..steps) {
                sprite.alpha = from + (target - from) * (s.toFloat() / steps)
                delay(16)
            }
            if (target <= 0f) state.sprites.remove(layer)
        }
    }

    private fun crossFadeBackground(name: String, ms: Int) {
        val img = images.get(name)
        state.prevBgImage = state.bgImage
        state.prevBgAlpha = if (state.bgImage != null) 1f else 0f
        state.bgImage = img
        state.bgName = name
        if (ms <= 16 || state.prevBgImage == null) { state.prevBgAlpha = 0f; return }
        scope.launch {
            val steps = (ms / 16).coerceIn(1, 240)
            for (s in steps downTo 0) {
                state.prevBgAlpha = s.toFloat() / steps
                delay(16)
            }
            state.prevBgImage = null
        }
    }

    private fun shake(power: Int, ms: Int) {
        scope.launch {
            val steps = (ms / 16).coerceIn(1, 120)
            val amp = power.coerceIn(1, 60).toFloat()
            for (s in 0 until steps) {
                val decay = 1f - s.toFloat() / steps
                state.shakeX = (Random.nextFloat() - 0.5f) * amp * decay
                state.shakeY = (Random.nextFloat() - 0.5f) * amp * decay
                delay(16)
            }
            state.shakeX = 0f
            state.shakeY = 0f
        }
    }

    // ---- command dispatch -------------------------------------------------

    private suspend fun command(rawName: String, args: List<Expr>) {
        val name = rawName.removePrefix("Mod")
        when (name) {
            // ---------- text ----------
            "OutputLine" -> {
                val jpName = str(args.getOrNull(0))
                val jpText = str(args.getOrNull(1))
                val enName = str(args.getOrNull(2))
                val enText = str(args.getOrNull(3))
                val modeArg = args.getOrNull(4)
                val mode = if (modeArg is Expr.Id) LINE_MODES[modeArg.name] ?: 0 else num(args, 4, 0)
                val useEn = settings.english && (enText.isNotEmpty() || enName.isNotEmpty())
                val speaker = cleanName(if (useEn) enName else jpName)
                val body = cleanText(if (useEn) enText else jpText)
                outputLine(speaker, body, mode)
            }
            "OutputLineAll" -> {
                val body = cleanText(str(args.getOrNull(1)).ifEmpty { str(args.getOrNull(0)) })
                val modeArg = args.getOrNull(2)
                val mode = if (modeArg is Expr.Id) LINE_MODES[modeArg.name] ?: 0 else num(args, 2, 0)
                outputLine("", body, mode)
            }
            "ClearMessage", "ClearText" -> {
                state.text = ""
                state.speaker = ""
                state.visibleChars = 0
            }
            "DisableWindow", "EnableWindow", "SetValidityOfInput", "SetSpeedOfMessage",
            "SetFontSize", "SetWindowPos", "SetWindowSize", "SetNowLoadingAnimation",
            "SetSkipDisabled", "SetGUIPosition", "DisableAutoMode" -> {}

            // ---------- waiting ----------
            "Wait", "WaitForTime" -> {
                val ms = num(args, 0, 0)
                if (!fastForward) delay(ms.coerceIn(0, 10_000).toLong()) else delay(1)
            }
            "WaitForSoundFade", "WaitForBGMFade" -> if (!fastForward) delay(num(args, 1, 200).toLong().coerceIn(0, 5000))
            "WaitForInput", "ClickWait" -> waitClick()

            // ---------- background ----------
            "DrawScene", "DrawBG", "ChangeScene", "DrawSceneWithMask", "DrawSceneWithMaskSpecify" -> {
                val img = str(args.getOrNull(0))
                val ms = lastTime(args, 400)
                crossFadeBackground(img, ms)
                if (!fastForward) delay(minOf(ms, 600).toLong())
            }
            "DrawFilm", "SetScreenAspect", "ScreenTransition" -> {}
            "FadeOutScene", "FadeOutBG" -> {
                val ms = lastTime(args, 400)
                crossFadeBackground("", ms)
                state.sprites.clear()
            }

            // ---------- sprites ----------
            "DrawCharacter", "DrawCharacterWithFiltering" -> {
                val layer = num(args, 0, 1)
                val pos = num(args, 1, 0)
                val tex = str(args.getOrNull(2))
                drawSprite(layer, tex, pos, lastTime(args, 200))
            }
            "DrawBustshot", "DrawBustshotWithFiltering" -> {
                val layer = num(args, 0, 1)
                val tex = str(args.getOrNull(1))
                val pos = num(args, 2, 0)
                drawSprite(layer, tex, pos, lastTime(args, 200))
            }
            "DrawSprite", "DrawSpriteWithFiltering" -> {
                val layer = num(args, 0, 1)
                val tex = str(args.getOrNull(1))
                drawSprite(layer, tex, num(args, 2, 0), lastTime(args, 200))
            }
            "FadeBustshot", "FadeBustshotWithFiltering", "FadeSprite", "FadeCharacter" -> {
                val layer = num(args, 0, 1)
                fadeLayer(layer, 0f, lastTime(args, 200))
                if (!fastForward) delay(minOf(lastTime(args, 200), 400).toLong())
            }
            "FadeAllBustshots", "ClearAllBustshots", "FadeAllSprites" -> {
                val ms = lastTime(args, 200)
                for (k in state.sprites.keys.toList()) fadeLayer(k, 0f, ms)
                if (!fastForward) delay(minOf(ms, 400).toLong())
            }
            "MoveBustshot", "MoveSprite" -> {
                val layer = num(args, 0, 1)
                state.sprites[layer]?.xFraction = positionFraction(num(args, 2, 0))
            }

            // ---------- effects ----------
            "ShakeScreen", "ShakeScreenWithValues", "Shake" -> {
                shake(num(args, 1, 12), num(args, 0, 400))
                if (!fastForward) delay(120)
            }
            "DrawScreenFlash", "ScreenFlash" -> {
                scope.launch {
                    state.screenFlashAlpha = 1f
                    val steps = 18
                    for (s in steps downTo 0) { state.screenFlashAlpha = s / steps.toFloat(); delay(16) }
                }
                if (!fastForward) delay(150)
            }

            // ---------- audio ----------
            "PlayBGM" -> audio.play("bgm", num(args, 0, 0), str(args.getOrNull(1)), num(args, 2, 128), true)
            "StopBGM" -> audio.stop("bgm", num(args, 0, 0))
            "FadeOutBGM", "FadeBGM" -> audio.fadeOut("bgm", num(args, 0, 0), num(args, 1, 500))
            "PlaySE", "PlaySe" -> audio.play("se", num(args, 0, 0), str(args.getOrNull(1)), num(args, 2, 128), false)
            "FadeOutSE", "StopSE" -> audio.fadeOut("se", num(args, 0, 0), num(args, 1, 200))
            "PlayVoice" -> {
                val v = str(args.getOrNull(1))
                lastVoice = v
                audio.play("voice", num(args, 0, 0), v, num(args, 2, 256), false)
            }
            "PlayVoiceLS", "PlayVoiceLSC" -> {
                val v = str(args.getOrNull(2))
                lastVoice = v
                audio.play("voice", num(args, 1, 0), v, num(args, 3, 256), false)
            }
            "StopVoice" -> audio.stop("voice", num(args, 0, 0))

            // ---------- flags ----------
            "SetGlobalFlag", "SetLocalFlag", "SetFlag" -> setFlag(str(args.getOrNull(0)), num(args, 1, 0))
            "IncrementGlobalFlag", "IncrementFlag" ->
                setFlag(str(args.getOrNull(0)), flagValue(str(args.getOrNull(0))) + num(args, 1, 1))

            // ---------- choices ----------
            "AddChoice", "SetChoice" -> pendingChoices.add(str(args.getOrNull(0)) to str(args.getOrNull(1)))
            "ShowChoices", "DisplayChoices", "ChoiceSelection" -> showChoices()

            // ---------- flow ----------
            "CallScript", "LoadScript", "RunScript" -> callScript(str(args.getOrNull(0)))
            "JumpScript", "NextScript", "GotoScript", "ChangeScript" -> {
                val target = str(args.getOrNull(0))
                if (target.isNotEmpty()) jumpToScript(target)
            }
            "CallSection", "CallBlock" -> callSection(str(args.getOrNull(0)))
            "JumpSection", "Goto", "JumpBlock" -> {
                val label = str(args.getOrNull(0)).lowercase()
                val f = stack.lastOrNull() ?: return
                f.program.labels[label]?.let { f.ip = it }
            }
            "ReturnSection", "Return" -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
            "EndScenario", "GameEnd", "ReturnToTitle", "ExitScript" -> {
                stack.clear()
                running = false
            }
            "SaveFlagsToDisk", "SaveSystemData", "LoadSystemData" -> {}
            else -> {
                // Unknown command: ignore so playback never breaks on a new mod command.
                state.status = ""
            }
        }
    }

    private fun lastTime(args: List<Expr>, def: Int): Int {
        for (i in args.indices.reversed()) {
            val a = args[i]
            if (a is Expr.Num && a.v in 1..20000) return a.v
        }
        return def
    }

    private fun drawSprite(layer: Int, texture: String, pos: Int, ms: Int) {
        if (texture.isBlank()) { fadeLayer(layer, 0f, ms); return }
        val img = images.get(texture)
        val x = positionFraction(pos)
        val existing = state.sprites[layer]
        if (existing != null) {
            existing.name = texture
            existing.image = img
            existing.xFraction = x
            existing.scale = settings.spriteZoom
            if (existing.alpha < 1f) fadeLayer(layer, 1f, ms)
        } else {
            val s = Sprite(texture, img, x, if (ms > 16) 0f else 1f, settings.spriteZoom)
            state.sprites[layer] = s
            if (ms > 16) fadeLayer(layer, 1f, ms)
        }
    }

    private suspend fun outputLine(speaker: String, body: String, mode: Int) {
        if (body.isBlank() && speaker.isBlank()) return
        if (speaker.isNotEmpty()) state.speaker = speaker
        val continuing = mode == 1 || mode == 2
        val line = if (continuing && state.text.isNotEmpty()) state.text + body else body
        state.pushBacklog(state.speaker, body, lastVoice)
        lastVoice = ""
        typeOut(line)
        if (mode == 0 || mode == 3) waitClick()
    }

    private suspend fun showChoices() {
        if (pendingChoices.isEmpty()) return
        val list = pendingChoices.map { Choice(it.first, it.second) }
        pendingChoices = ArrayList()
        state.choices = list
        val gate = CompletableDeferred<String>()
        choiceGate = gate
        val target = gate.await()
        state.choices = emptyList()
        if (target.isNotEmpty()) {
            val f = stack.lastOrNull() ?: return
            val idx = f.program.labels[target.lowercase()]
            if (idx != null) f.ip = idx else callScript(target)
        }
    }

    private fun callScript(name: String) {
        if (name.isBlank()) return
        val prog = programFor(name) ?: run {
            state.status = "Missing script: $name"
            return
        }
        state.currentScript = name
        if (stack.size > 24) stack.removeAt(0)
        stack.add(Frame(name, prog, prog.entryPoint()))
    }

    private fun callSection(label: String) {
        val f = stack.lastOrNull() ?: return
        val idx = f.program.labels[label.lowercase()] ?: return
        stack.add(Frame(f.script, f.program, idx))
    }

    // ---- save and load ----------------------------------------------------

    fun snapshot(gameId: String, playTimeMs: Long): SaveSnapshot = SaveSnapshot(
        gameId = gameId,
        script = state.currentScript,
        frames = stack.map { SavedFrame(it.script, it.ip) },
        globals = HashMap(globals),
        bg = state.bgName,
        sprites = state.sprites.map { (k, v) -> SavedSprite(k, v.name, v.xFraction) },
        speaker = state.speaker,
        text = state.text,
        backlog = state.backlog.takeLast(80),
        savedAt = System.currentTimeMillis(),
        playTimeMs = playTimeMs
    )

    fun restore(snap: SaveSnapshot) {
        stop()
        stack.clear()
        globals.clear()
        globals.putAll(snap.globals)
        state.clearVisuals()
        state.backlog.clear()
        state.backlog.addAll(snap.backlog)
        for (fr in snap.frames) {
            val prog = programFor(fr.script) ?: continue
            stack.add(Frame(fr.script, prog, fr.ip))
        }
        if (stack.isEmpty()) start(snap.script)
        state.currentScript = snap.script
        if (snap.bg.isNotEmpty()) {
            state.bgImage = images.get(snap.bg)
            state.bgName = snap.bg
        }
        for (s in snap.sprites) {
            state.sprites[s.layer] = Sprite(s.name, images.get(s.name), s.x, 1f, settings.spriteZoom)
        }
        state.speaker = snap.speaker
        state.text = snap.text
        state.visibleChars = snap.text.length
        state.finished = false
    }

    // ---- text clean up ----------------------------------------------------

    private fun cleanName(raw: String): String =
        raw.replace("\\n", " ").replace("　", " ").trim().removeSuffix(":").trim()

    private fun cleanText(raw: String): String {
        var s = raw.replace("\\n", "\n").replace("<br>", "\n")
        s = Regex("<[^>]{1,24}>").replace(s, "")
        s = s.replace("　", " ")
        return s.trim()
    }
}
