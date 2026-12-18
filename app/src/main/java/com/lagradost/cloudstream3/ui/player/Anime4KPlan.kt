package com.lagradost.cloudstream3.ui.player

/**
 * Plans Anime4K upscaling as a chain of GL framebuffer passes.
 *
 * The shaders are mpv user shaders: passes are ordered by hook point, dimension
 * expressions are evaluated in RPN, and intermediate images are packed into
 * same-size texture slots by liveness so nothing is allocated per frame.
 */
internal const val ANIME4K_MEMORY_BUDGET_BYTES = 256L * 1024L * 1024L

internal data class Anime4KPassInfo(
    val hook: String?,
    val binds: List<String>,
    val save: String?,
    val width: List<String>,
    val height: List<String>,
    val whenExpr: List<String>,
    val body: String,
)

internal class Anime4KSlot(val width: Int, val height: Int)

internal class Anime4KInput(
    val sourceSlot: Int,
    val width: Int,
    val height: Int,
)

internal class Anime4KPassPlan(
    val fragmentShader: String,
    val outSlot: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val inputs: List<Anime4KInput>,
)

internal class Anime4KPlan(
    val outputWidth: Int,
    val outputHeight: Int,
    val slots: List<Anime4KSlot>,
    val passes: List<Anime4KPassPlan>,
    val poolBytes: Long,
    val outputBytes: Long,
) {
    val totalBytes: Long
        get() = poolBytes + outputBytes
}

internal fun anime4KChainFiles(mode: Anime4KMode, quality: Anime4KQuality): List<String> {
    if (mode == Anime4KMode.OFF) return emptyList()
    val q = quality.suffix
    fun shader(name: String) = name.replace("{q}", q)
    return when (mode) {
        Anime4KMode.A -> listOf(
            "Anime4K_Clamp_Highlights.glsl",
            shader("Anime4K_Restore_CNN_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
            "Anime4K_AutoDownscalePre_x2.glsl",
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
        )
        Anime4KMode.B -> listOf(
            "Anime4K_Clamp_Highlights.glsl",
            shader("Anime4K_Restore_CNN_Soft_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
            "Anime4K_AutoDownscalePre_x2.glsl",
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
        )
        Anime4KMode.C -> listOf(
            "Anime4K_Clamp_Highlights.glsl",
            shader("Anime4K_Upscale_Denoise_CNN_x2_{q}.glsl"),
            "Anime4K_AutoDownscalePre_x2.glsl",
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
        )
        Anime4KMode.A_PLUS -> listOf(
            "Anime4K_Clamp_Highlights.glsl",
            shader("Anime4K_Restore_CNN_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
            "Anime4K_AutoDownscalePre_x2.glsl",
            shader("Anime4K_Restore_CNN_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
        )
        Anime4KMode.B_PLUS -> listOf(
            "Anime4K_Clamp_Highlights.glsl",
            shader("Anime4K_Restore_CNN_Soft_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
            "Anime4K_AutoDownscalePre_x2.glsl",
            shader("Anime4K_Restore_CNN_Soft_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
        )
        Anime4KMode.C_PLUS -> listOf(
            "Anime4K_Clamp_Highlights.glsl",
            shader("Anime4K_Upscale_Denoise_CNN_x2_{q}.glsl"),
            "Anime4K_AutoDownscalePre_x2.glsl",
            shader("Anime4K_Restore_CNN_{q}.glsl"),
            shader("Anime4K_Upscale_CNN_x2_{q}.glsl"),
        )
        Anime4KMode.OFF -> emptyList()
    }
}

private val WHITESPACE = Regex("\\s+")

private fun tokens(value: String): List<String> =
    if (value.isEmpty()) emptyList() else value.split(WHITESPACE)

internal fun parseAnime4KShader(text: String): List<Anime4KPassInfo> {
    val passes = ArrayList<Anime4KPassInfo>()
    var active = false
    var hook: String? = null
    val binds = ArrayList<String>()
    var save: String? = null
    var width: List<String> = emptyList()
    var height: List<String> = emptyList()
    var whenExpr: List<String> = emptyList()
    val bodyLines = ArrayList<String>()

    fun flush() {
        if (active) {
            val body = bodyLines.joinToString("\n")
            if (body.isNotBlank()) {
                passes.add(
                    Anime4KPassInfo(
                        hook = hook,
                        binds = binds.toList(),
                        save = save,
                        width = width,
                        height = height,
                        whenExpr = whenExpr,
                        body = body,
                    ),
                )
            }
        }
        active = false
        hook = null
        binds.clear()
        save = null
        width = emptyList()
        height = emptyList()
        whenExpr = emptyList()
        bodyLines.clear()
    }

    for (rawLine in text.lineSequence()) {
        val line = rawLine.trim()
        if (line.startsWith("//!DESC")) {
            flush()
            active = true
            continue
        }
        if (!active) continue
        if (line.startsWith("//!")) {
            val rest = line.substring(3).trim()
            val key = rest.substringBefore(' ').trim()
            val value = if (rest.contains(' ')) rest.substringAfter(' ').trim() else ""
            when (key) {
                "HOOK" -> hook = value
                "BIND" -> if (value.isNotEmpty()) binds.add(value)
                "SAVE" -> save = value
                "WIDTH" -> width = tokens(value)
                "HEIGHT" -> height = tokens(value)
                "WHEN" -> whenExpr = tokens(value)
            }
            continue
        }
        bodyLines.add(rawLine)
    }
    flush()
    return passes
}

/** Loads the shaders of [mode]/[quality] and orders their passes like mpv (MAIN, then PREKERNEL). */
internal fun loadAnime4KChain(
    mode: Anime4KMode,
    quality: Anime4KQuality,
    loadShader: (String) -> String?,
): List<Anime4KPassInfo>? {
    val all = ArrayList<Anime4KPassInfo>()
    for (file in anime4KChainFiles(mode, quality)) {
        val text = loadShader(file) ?: return null
        all.addAll(parseAnime4KShader(text))
    }
    return all.filter { it.hook == "MAIN" } + all.filter { it.hook == "PREKERNEL" }
}

private class A4KImage(val id: Int, val w: Int, val h: Int, val isInput: Boolean = false) {
    var last: Int = -1
    var slot: Int = -1
}

private class A4KUsed(val image: A4KImage)

private class A4KRawPass(
    val hook: String,
    val out: A4KImage,
    val used: List<A4KUsed>,
    val info: Anime4KPassInfo,
)

private class RpnContext(
    val state: Map<String, A4KImage>,
    val hooked: A4KImage,
    val native: A4KImage,
    val output: A4KImage,
) {
    fun image(name: String): A4KImage? = when (name) {
        "HOOKED" -> hooked
        "NATIVE" -> native
        "OUTPUT" -> output
        else -> state[name]
    }
}

private fun evalRpn(tokens: List<String>, ctx: RpnContext): Double? {
    val stack = ArrayList<Double>()
    for (token in tokens) {
        when (token) {
            "*", "/", "+", "-", "<", ">", "=" -> {
                if (stack.size < 2) return null
                val b = stack.removeAt(stack.size - 1)
                val a = stack.removeAt(stack.size - 1)
                val value = when (token) {
                    "*" -> a * b
                    "/" -> a / b
                    "+" -> a + b
                    "-" -> a - b
                    "<" -> if (a < b) 1.0 else 0.0
                    ">" -> if (a > b) 1.0 else 0.0
                    else -> if (a == b) 1.0 else 0.0
                }
                stack.add(value)
            }
            else -> {
                if (token.endsWith(".w") || token.endsWith(".h")) {
                    val image = ctx.image(token.dropLast(2)) ?: return null
                    stack.add((if (token.endsWith(".w")) image.w else image.h).toDouble())
                } else {
                    stack.add(token.toDoubleOrNull() ?: return null)
                }
            }
        }
    }
    return if (stack.size == 1) stack[0] else null
}

private val A4K_MACRO_RE =
    Regex("\\b([A-Za-z_][A-Za-z0-9_]*)_(texOff|tex|pos|pt|size)\\b")
private val A4K_PRECISION_LINE_RE = Regex("^\\s*precision\\s+\\w+\\s+float\\s*;\\s*$")
private val A4K_DYNAMIC_INDEX_RE =
    Regex("([A-Za-z_][A-Za-z0-9_]*_tex\\()(.*?)\\)\\[i(\\d+)\\.y \\* 2 \\+ i\\3\\.x\\]")

private const val A4K_COMP = """float a4k_comp(vec4 v, int idx) {
  if (idx == 0) return v.x;
  if (idx == 1) return v.y;
  if (idx == 2) return v.z;
  return v.w;
}
"""

internal fun referencedAnime4KNames(body: String): List<String> {
    val names = ArrayList<String>()
    for (match in A4K_MACRO_RE.findAll(body)) {
        val name = match.groupValues[1]
        if (name !in names) names.add(name)
    }
    return names
}

internal fun generateAnime4KFragmentShader(rawBody: String, usedNames: List<String>): String {
    val withoutPrecision = rawBody.lines()
        .filterNot { A4K_PRECISION_LINE_RE.matches(it) }
        .joinToString("\n")
    val body = A4K_DYNAMIC_INDEX_RE.replace(withoutPrecision) { match ->
        val groups = match.groupValues
        "a4k_comp(${groups[1]}${groups[2]}), i${groups[3]}.y * 2 + i${groups[3]}.x)"
    }
    val out = StringBuilder()
    out.append("#version 100\n")
    out.append("#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n")
    out.append("#else\nprecision mediump float;\n#endif\n")
    out.append("varying vec2 vTexSamplingCoord;\n")
    out.append(A4K_COMP)
    usedNames.forEachIndexed { index, _ ->
        out.append("uniform sampler2D uTex_$index;\n")
        out.append("uniform vec2 uSize_$index;\n")
        out.append("uniform vec2 uPt_$index;\n")
    }
    usedNames.forEachIndexed { index, name ->
        out.append("#define ${name}_size uSize_$index\n")
        out.append("#define ${name}_pt uPt_$index\n")
        out.append("#define ${name}_pos vTexSamplingCoord\n")
        out.append("#define ${name}_tex(pos) texture2D(uTex_$index, pos)\n")
        out.append("#define ${name}_texOff(off) ${name}_tex(${name}_pos + ${name}_pt * vec2(off))\n")
    }
    out.append(body)
    if (!body.endsWith("\n")) out.append('\n')
    out.append("void main() { gl_FragColor = hook(); }\n")
    return out.toString()
}

internal fun buildAnime4KPlan(
    orderedPasses: List<Anime4KPassInfo>,
    inputWidth: Int,
    inputHeight: Int,
    scale: Int,
    maxTextureSize: Int,
    maxTextureUnits: Int,
    budgetBytes: Long = ANIME4K_MEMORY_BUDGET_BYTES,
): Anime4KPlan? {
    if (inputWidth <= 0 || inputHeight <= 0 || scale <= 0) return null
    if (maxTextureSize <= 0 || maxTextureUnits <= 0) return null
    if (inputWidth > maxTextureSize || inputHeight > maxTextureSize) return null
    val outWidthLong = inputWidth.toLong() * scale
    val outHeightLong = inputHeight.toLong() * scale
    if (outWidthLong > maxTextureSize || outHeightLong > maxTextureSize) return null
    val ow = outWidthLong.toInt()
    val oh = outHeightLong.toInt()

    val native = A4KImage(0, inputWidth, inputHeight, isInput = true)
    val output = A4KImage(1, ow, oh)
    val state = HashMap<String, A4KImage>()
    state["OUTPUT"] = output
    state["MAIN"] = native
    var main = native
    var hooked = native
    var phasePrekernel = false
    var nextId = 2
    val raw = ArrayList<A4KRawPass>()

    for (pass in orderedPasses) {
        val hook = pass.hook ?: continue
        if (hook != "MAIN" && hook != "PREKERNEL") continue
        if (hook == "PREKERNEL" && !phasePrekernel) {
            phasePrekernel = true
            hooked = main
            state["PREKERNEL"] = main
        }
        if (pass.whenExpr.isNotEmpty()) {
            val condition = evalRpn(pass.whenExpr, RpnContext(state, hooked, native, output)) ?: return null
            if (condition == 0.0) continue
        }
        val bindImages = HashMap<String, A4KImage>()
        var missing = false
        for (bind in pass.binds) {
            val image = when {
                bind == "HOOKED" || bind == hook -> hooked
                bind == "NATIVE" -> native
                bind == "OUTPUT" -> output
                else -> state[bind]
            }
            if (image == null) {
                missing = true
                break
            }
            bindImages[bind] = image
        }
        if (missing) continue

        val sizeCtx = RpnContext(state, hooked, native, output)
        val width = if (pass.width.isNotEmpty()) {
            Math.round(evalRpn(pass.width, sizeCtx) ?: return null).toInt()
        } else {
            hooked.w
        }
        val height = if (pass.height.isNotEmpty()) {
            Math.round(evalRpn(pass.height, sizeCtx) ?: return null).toInt()
        } else {
            hooked.h
        }
        if (width <= 0 || height <= 0 || width > maxTextureSize || height > maxTextureSize) return null

        val usedNames = referencedAnime4KNames(pass.body)
        if (usedNames.size > maxTextureUnits) return null
        val used = ArrayList<A4KUsed>(usedNames.size)
        for (name in usedNames) {
            val image = if (name == "HOOKED" || name == hook) {
                hooked
            } else {
                bindImages[name] ?: return null
            }
            val sampled = Regex("\\b" + Regex.escape(name) + "_(?:texOff|tex)\\b")
                .containsMatchIn(pass.body)
            if (!sampled) return null
            used.add(A4KUsed(image))
        }

        val out = A4KImage(nextId++, width, height)
        val store = pass.save?.takeIf { it.isNotEmpty() } ?: hook
        raw.add(A4KRawPass(hook, out, used, pass))
        state[store] = out
        if (hook == "MAIN" && store == "MAIN") {
            main = out
            hooked = out
        } else if (hook == "PREKERNEL" && store == "PREKERNEL") {
            hooked = out
        }
    }

    val finalImage = hooked
    // Drop passes that do not contribute to the final hooked image.
    val live = HashSet<Int>()
    live.add(finalImage.id)
    val keep = BooleanArray(raw.size)
    for (index in raw.indices.reversed()) {
        val pass = raw[index]
        if (pass.out.id in live) {
            keep[index] = true
            for (item in pass.used) live.add(item.image.id)
        }
    }
    val passes = ArrayList<A4KRawPass>()
    for (index in raw.indices) if (keep[index]) passes.add(raw[index])
    if (passes.isEmpty() || passes.last().out !== finalImage) return null
    if (finalImage.w != ow || finalImage.h != oh) return null

    // Each image lives from the pass that writes it to the last pass that reads it.
    for (index in passes.indices) {
        for (item in passes[index].used) {
            if (index > item.image.last) item.image.last = index
        }
    }
    val slots = ArrayList<Anime4KSlot>()
    val activeBySize = HashMap<Long, ArrayList<IntArray>>()
    for (index in 0 until passes.size - 1) {
        val image = passes[index].out
        if (image.last <= index) return null
        val key = (image.w.toLong() shl 32) or (image.h.toLong() and 0xffffffffL)
        val active = activeBySize.getOrPut(key) { ArrayList() }
        var chosen: IntArray? = null
        for (candidate in active) {
            if (candidate[1] < index && (chosen == null || candidate[1] < chosen[1])) {
                chosen = candidate
            }
        }
        if (chosen != null) {
            chosen[1] = image.last
            image.slot = chosen[0]
        } else {
            val slotIndex = slots.size
            slots.add(Anime4KSlot(image.w, image.h))
            active.add(intArrayOf(slotIndex, image.last))
            image.slot = slotIndex
        }
    }

    var poolBytes = 0L
    for (slot in slots) poolBytes += slot.width.toLong() * slot.height * 8L
    val outputBytes = ow.toLong() * oh * 4L
    if (poolBytes + outputBytes > budgetBytes) return null

    val plannedPasses = ArrayList<Anime4KPassPlan>(passes.size)
    for (index in passes.indices) {
        val pass = passes[index]
        val inputs = ArrayList<Anime4KInput>(pass.used.size)
        for (item in pass.used) {
            val image = item.image
            if (!image.isInput && image.slot < 0) return null
            inputs.add(
                Anime4KInput(
                    sourceSlot = if (image.isInput) -1 else image.slot,
                    width = image.w,
                    height = image.h,
                ),
            )
        }
        val usedNames = referencedAnime4KNames(pass.info.body)
        val fragmentShader = generateAnime4KFragmentShader(pass.info.body, usedNames)
        val isFinalPass = index == passes.size - 1
        plannedPasses.add(
            Anime4KPassPlan(
                fragmentShader = fragmentShader,
                outSlot = if (isFinalPass) -1 else pass.out.slot,
                targetWidth = pass.out.w,
                targetHeight = pass.out.h,
                inputs = inputs,
            ),
        )
    }
    return Anime4KPlan(
        outputWidth = ow,
        outputHeight = oh,
        slots = slots,
        passes = plannedPasses,
        poolBytes = poolBytes,
        outputBytes = outputBytes,
    )
}
