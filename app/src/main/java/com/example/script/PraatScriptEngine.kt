package com.example.script

import com.example.dsp.FormantAnalyzer
import com.example.dsp.FormulaEvaluator
import com.example.dsp.PitchAnalyzer
import com.example.dsp.SpectralAnalyzer
import com.example.dsp.SynthesisAndManipulation
import com.example.model.FormantObject
import com.example.model.IntensityObject
import com.example.model.PictureCommand
import com.example.model.PitchObject
import com.example.model.PraatObject
import com.example.model.SoundObject
import com.example.model.TextGridObject
import java.util.Locale

data class ScriptExecutionResult(
    val infoLog: String,
    val createdObjects: List<PraatObject>,
    val pictureCommands: List<PictureCommand>,
    val errorMessage: String? = null
)

object PraatScriptEngine {

    data class ScriptTemplate(
        val title: String,
        val description: String,
        val code: String
    )

    val TEMPLATES = listOf(
        ScriptTemplate(
            title = "Pitch & Formant Report",
            description = "Analyzes the selected Sound and prints F0, F1, F2, and F3 statistics.",
            code = """
# Praat Script: Pitch & Formant Acoustic Summary
clearinfo
writeInfoLine: "=== Acoustic Phonetics Report ==="
pitch = To Pitch: 0.0, 75, 600
meanF0 = Get mean: 0, 0, "Hertz"
minF0 = Get minimum: 0, 0, "Hertz", "Parabolic"
maxF0 = Get maximum: 0, 0, "Hertz", "Parabolic"
appendInfoLine: "Mean F0: ", meanF0, " Hz (min=", minF0, ", max=", maxF0, ")"

selectObject: 1
formant = To Formant (burg): 0.0, 5, 5500, 0.025, 50
f1 = Get mean: 1, 0, 0, "Hertz"
f2 = Get mean: 2, 0, 0, "Hertz"
f3 = Get mean: 3, 0, 0, "Hertz"
appendInfoLine: "Mean Formants -> F1: ", f1, " Hz | F2: ", f2, " Hz | F3: ", f3, " Hz"
""".trimIndent()
        ),
        ScriptTemplate(
            title = "Synthesize Vowel Scale",
            description = "Generates /i/, /a/, /u/ vowels and draws F0 in Picture.",
            code = """
clearinfo
writeInfoLine: "Synthesizing corner vowels /i/, /a/, /u/..."
Create Vowel: "vowel_i", 140, 120, 280, 2250, 2890, 0.5
Create Vowel: "vowel_a", 130, 110, 710, 1100, 2540, 0.5
Create Vowel: "vowel_u", 135, 115, 310, 870, 2250, 0.5
To Pitch: 0.0, 75, 600
Erase all
Draw inner box
Draw: 0, 0, 50, 300
Text top: "Corner Vowel /u/ F0 Contour"
Marks bottom every: 0.1, "Time (s)"
appendInfoLine: "Done! Check Objects list & Picture tab."
""".trimIndent()
        ),
        ScriptTemplate(
            title = "Harmonic Sweep & Loop",
            description = "Demonstrates Praat `for` loops, formulas, and Intensity analysis.",
            code = """
clearinfo
for i from 1 to 3
    freq = 220 * i
    Create Sound from formula: "sine_" + string$(freq), 1, 0, 0.4, 16000, "0.5 * sin(2 * pi * " + string$(freq) + " * x)"
    int = To Intensity: 100, 0
    meanDb = Get mean: 0, 0
    appendInfoLine: "Harmonic ", i, " (", freq, " Hz) -> Intensity = ", meanDb, " dB"
endfor
""".trimIndent()
        )
    )

    fun run(
        script: String,
        initialObjects: List<PraatObject>,
        initialSelectedIds: Set<String>
    ): ScriptExecutionResult {
        val objects = initialObjects.toMutableList()
        val selectedIds = initialSelectedIds.toMutableSet()
        val created = mutableListOf<PraatObject>()
        val picture = mutableListOf<PictureCommand>()
        val info = StringBuilder()

        val numVars = mutableMapOf<String, Double>()
        val strVars = mutableMapOf<String, String>()

        val lines = script.lines().map { it.trim() }

        fun findMatchingEnd(startIdx: Int, openKw: String, closeKw: String): Int {
            var depth = 0
            for (i in startIdx until lines.size) {
                val l = lines[i]
                if (l.startsWith("$openKw ")) depth++
                if (l == closeKw || l.startsWith("$closeKw ")) {
                    depth--
                    if (depth == 0) return i
                }
            }
            return lines.lastIndex
        }

        fun evalStringExpr(exprRaw: String): String {
            val expr = exprRaw.trim()
            if (expr.contains("+") && expr.contains("\"")) {
                val parts = splitTopLevelPlus(expr)
                return parts.joinToString("") { part ->
                    val p = part.trim()
                    if (p.startsWith("\"") && p.endsWith("\"") && p.length >= 2) {
                        interpolateVars(p.substring(1, p.length - 1), numVars, strVars)
                    } else if (p.startsWith("string$(") && p.endsWith(")")) {
                        val inner = p.substring(8, p.length - 1)
                        val v = FormulaEvaluator.evaluate(inner, numVars)
                        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.2f", v)
                    } else if (strVars.containsKey(p)) {
                        strVars[p] ?: ""
                    } else {
                        val v = FormulaEvaluator.evaluate(p, numVars)
                        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.3f", v)
                    }
                }
            }
            if (expr.startsWith("\"") && expr.endsWith("\"") && expr.length >= 2) {
                return interpolateVars(expr.substring(1, expr.length - 1), numVars, strVars)
            }
            if (strVars.containsKey(expr)) return strVars[expr] ?: ""
            val v = FormulaEvaluator.evaluate(expr, numVars)
            return if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.3f", v)
        }

        fun currentSelectedObject(): PraatObject? =
            objects.lastOrNull { it.id in selectedIds } ?: objects.lastOrNull()

        fun addAndSelect(obj: PraatObject): Int {
            objects.add(obj)
            created.add(obj)
            selectedIds.clear()
            selectedIds.add(obj.id)
            return objects.size
        }

        fun execBlock(fromIdx: Int, toIdx: Int) {
            var pc = fromIdx
            while (pc <= toIdx) {
                val line = lines[pc]
                if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                    pc++
                    continue
                }

                // Control flow: for
                if (line.startsWith("for ")) {
                    val endIdx = findMatchingEnd(pc, "for", "endfor")
                    val regex = Regex("""^for\s+([a-zA-Z_]\w*)\s+from\s+(.+?)\s+to\s+(.+)$""")
                    val m = regex.find(line)
                    if (m != null) {
                        val varName = m.groupValues[1]
                        val startVal = FormulaEvaluator.evaluate(m.groupValues[2], numVars).toInt()
                        val endVal = FormulaEvaluator.evaluate(m.groupValues[3], numVars).toInt()
                        for (v in startVal..endVal) {
                            numVars[varName] = v.toDouble()
                            execBlock(pc + 1, endIdx - 1)
                        }
                    }
                    pc = endIdx + 1
                    continue
                }

                // Control flow: if
                if (line.startsWith("if ")) {
                    val endIdx = findMatchingEnd(pc, "if", "endif")
                    val condExpr = line.removePrefix("if ").trim()
                    val cond = FormulaEvaluator.evaluate(condExpr, numVars) != 0.0
                    var elseIdx = -1
                    var depth = 0
                    for (k in pc..endIdx) {
                        if (lines[k].startsWith("if ")) depth++
                        else if (lines[k] == "endif") depth--
                        else if (lines[k] == "else" && depth == 1) elseIdx = k
                    }
                    if (cond) {
                        val blockEnd = if (elseIdx > 0) elseIdx - 1 else endIdx - 1
                        execBlock(pc + 1, blockEnd)
                    } else if (elseIdx > 0) {
                        execBlock(elseIdx + 1, endIdx - 1)
                    }
                    pc = endIdx + 1
                    continue
                }

                if (line == "clearinfo") {
                    info.clear()
                    pc++
                    continue
                }

                if (line.startsWith("writeInfoLine:") || line.startsWith("appendInfoLine:")) {
                    val isWrite = line.startsWith("writeInfoLine:")
                    if (isWrite) info.clear()
                    val argsRaw = line.substringAfter(':').trim()
                    val args = splitArgs(argsRaw)
                    info.appendLine(args.joinToString("") { evalStringExpr(it) })
                    pc++
                    continue
                }

                // Check assignment: var = command or expression
                val assignMatch = Regex("""^([a-zA-Z_]\w*\$?)\s*=\s*(.+)$""").find(line)
                if (assignMatch != null && !line.startsWith("if ")) {
                    val targetVar = assignMatch.groupValues[1]
                    val rhs = assignMatch.groupValues[2].trim()
                    if (targetVar.endsWith("$")) {
                        strVars[targetVar] = evalStringExpr(rhs)
                    } else if (rhs.contains(":")) {
                        val result = executeCommand(rhs, objects, selectedIds, currentSelectedObject(), ::addAndSelect, ::evalStringExpr, numVars, picture)
                        if (result != null) numVars[targetVar] = result
                    } else {
                        numVars[targetVar] = FormulaEvaluator.evaluate(rhs, numVars)
                    }
                    pc++
                    continue
                }

                // Standalone command
                executeCommand(line, objects, selectedIds, currentSelectedObject(), ::addAndSelect, ::evalStringExpr, numVars, picture)
                pc++
            }
        }

        return try {
            execBlock(0, lines.lastIndex)
            ScriptExecutionResult(
                infoLog = info.toString().ifBlank { "Script finished (${created.size} object(s) created)." },
                createdObjects = created,
                pictureCommands = picture
            )
        } catch (e: Exception) {
            ScriptExecutionResult(
                infoLog = info.toString(),
                createdObjects = created,
                pictureCommands = picture,
                errorMessage = e.message ?: "Script execution error"
            )
        }
    }

    private fun executeCommand(
        rawCmd: String,
        objects: MutableList<PraatObject>,
        selectedIds: MutableSet<String>,
        selected: PraatObject?,
        addAndSelect: (PraatObject) -> Int,
        evalStringExpr: (String) -> String,
        numVars: Map<String, Double>,
        picture: MutableList<PictureCommand>
    ): Double? {
        val cmdName = rawCmd.substringBefore(':').trim()
        val argsRaw = if (rawCmd.contains(':')) rawCmd.substringAfter(':').trim() else ""
        val args = if (argsRaw.isBlank()) emptyList() else splitArgs(argsRaw)

        fun numArg(idx: Int, default: Double): Double =
            args.getOrNull(idx)?.let { FormulaEvaluator.evaluate(it, numVars) } ?: default

        fun strArg(idx: Int, default: String): String =
            args.getOrNull(idx)?.let { evalStringExpr(it) } ?: default

        return when {
            cmdName.equals("Erase all", ignoreCase = true) -> {
                picture.clear(); null
            }
            cmdName.equals("Draw inner box", ignoreCase = true) -> {
                picture.add(PictureCommand.DrawInnerBox); null
            }
            cmdName.equals("Text top", ignoreCase = true) -> {
                picture.add(PictureCommand.TextTop(strArg(0, "Figure"))); null
            }
            cmdName.equals("Marks bottom every", ignoreCase = true) -> {
                picture.add(PictureCommand.MarksBottom(numArg(0, 0.1), strArg(1, "Time (s)"))); null
            }
            cmdName.equals("Marks left every", ignoreCase = true) -> {
                picture.add(PictureCommand.MarksLeft(numArg(0, 50.0), strArg(1, ""))); null
            }
            cmdName.equals("selectObject", ignoreCase = true) -> {
                selectedIds.clear()
                val idx = numArg(0, 1.0).toInt() - 1
                objects.getOrNull(idx)?.let { selectedIds.add(it.id) }
                null
            }
            cmdName.equals("Create Sound from formula", ignoreCase = true) -> {
                val name = strArg(0, "formula")
                val ch = numArg(1, 1.0).toInt()
                val t0 = numArg(2, 0.0)
                val t1 = numArg(3, 1.0)
                val sr = numArg(4, 44100.0).toInt()
                val formula = strArg(5, "0.5 * sin(2 * pi * 440 * x)")
                addAndSelect(SynthesisAndManipulation.createFromFormula(name, ch, t0, t1, sr, formula)).toDouble()
            }
            cmdName.equals("Create Sound as tone complex", ignoreCase = true) -> {
                val name = strArg(0, "toneComplex")
                val t0 = numArg(1, 0.0)
                val t1 = numArg(2, 1.0)
                val sr = numArg(3, 44100.0).toInt()
                val f0 = numArg(4, 100.0)
                addAndSelect(SynthesisAndManipulation.createToneComplex(name, t0, t1, sr, f0, f0)).toDouble()
            }
            cmdName.equals("Create Vowel", ignoreCase = true) -> {
                val name = strArg(0, "vowel")
                val f0s = numArg(1, 130.0)
                val f0e = numArg(2, 110.0)
                val f1 = numArg(3, 500.0)
                val f2 = numArg(4, 1500.0)
                val f3 = numArg(5, 2500.0)
                val dur = numArg(6, 0.5)
                addAndSelect(SynthesisAndManipulation.createVowel(name, f0s, f0e, f1, f2, f3, 3500.0, dur)).toDouble()
            }
            cmdName.equals("To Pitch", ignoreCase = true) && selected is SoundObject -> {
                val pitch = PitchAnalyzer.analyze(
                    sound = selected,
                    timeStep = numArg(0, 0.0),
                    pitchFloor = numArg(1, 75.0),
                    pitchCeiling = numArg(2, 600.0)
                )
                addAndSelect(pitch).toDouble()
            }
            cmdName.equals("To Formant (burg)", ignoreCase = true) && selected is SoundObject -> {
                val formant = FormantAnalyzer.analyze(
                    sound = selected,
                    timeStep = numArg(0, 0.0),
                    maxNumberOfFormants = numArg(1, 5.0).toInt(),
                    maximumFormantHz = numArg(2, 5500.0),
                    windowLength = numArg(3, 0.025),
                    preEmphasisFromHz = numArg(4, 50.0)
                )
                addAndSelect(formant).toDouble()
            }
            cmdName.equals("To Intensity", ignoreCase = true) && selected is SoundObject -> {
                val intensity = SpectralAnalyzer.toIntensity(
                    sound = selected,
                    minimumPitchHz = numArg(0, 100.0),
                    timeStep = numArg(1, 0.0)
                )
                addAndSelect(intensity).toDouble()
            }
            cmdName.equals("To Spectrogram", ignoreCase = true) && selected is SoundObject -> {
                val spec = SpectralAnalyzer.toSpectrogram(
                    sound = selected,
                    windowLength = numArg(0, 0.005),
                    maximumFrequencyHz = numArg(1, 5000.0)
                )
                addAndSelect(spec).toDouble()
            }
            cmdName.equals("To TextGrid", ignoreCase = true) && selected is SoundObject -> {
                val tiers = strArg(0, "segments").split(" ").filter { it.isNotBlank() }
                val pts = strArg(1, "").split(" ").filter { it.isNotBlank() }.toSet()
                val tg = TextGridObject.createFromSpecs(
                    id = "tg_${System.nanoTime()}",
                    name = selected.name,
                    xmin = selected.xmin,
                    xmax = selected.xmax,
                    tierNames = tiers,
                    pointTierNames = pts
                )
                addAndSelect(tg).toDouble()
            }
            cmdName.equals("Scale peak", ignoreCase = true) && selected is SoundObject -> {
                val idx = objects.indexOfFirst { it.id == selected.id }
                if (idx >= 0) objects[idx] = selected.scalePeak(numArg(0, 0.99).toFloat())
                null
            }
            cmdName.equals("Reverse", ignoreCase = true) && selected is SoundObject -> {
                val idx = objects.indexOfFirst { it.id == selected.id }
                if (idx >= 0) objects[idx] = selected.reverse()
                null
            }
            cmdName.equals("Get mean", ignoreCase = true) -> {
                when (selected) {
                    is PitchObject -> selected.mean()
                    is FormantObject -> selected.mean(numArg(0, 1.0).toInt())
                    is IntensityObject -> selected.mean()
                    else -> Double.NaN
                }
            }
            cmdName.equals("Get minimum", ignoreCase = true) -> {
                when (selected) {
                    is PitchObject -> selected.minFreq()
                    is IntensityObject -> selected.minDb()
                    else -> Double.NaN
                }
            }
            cmdName.equals("Get maximum", ignoreCase = true) -> {
                when (selected) {
                    is PitchObject -> selected.maxFreq()
                    is IntensityObject -> selected.maxDb()
                    else -> Double.NaN
                }
            }
            cmdName.equals("Draw", ignoreCase = true) -> {
                when (selected) {
                    is SoundObject -> picture.add(PictureCommand.DrawSound(selected))
                    is PitchObject -> picture.add(PictureCommand.DrawPitch(selected, numArg(2, 50.0), numArg(3, 500.0)))
                    is IntensityObject -> picture.add(PictureCommand.DrawIntensity(selected))
                    is TextGridObject -> picture.add(PictureCommand.DrawTextGrid(selected))
                    else -> {}
                }
                null
            }
            cmdName.equals("Speckle", ignoreCase = true) -> {
                when (selected) {
                    is PitchObject -> picture.add(PictureCommand.DrawPitch(selected, numArg(2, 50.0), numArg(3, 500.0), speckle = true))
                    is FormantObject -> picture.add(PictureCommand.DrawFormants(selected))
                    else -> {}
                }
                null
            }
            else -> null
        }
    }

    private fun splitArgs(s: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var parenDepth = 0
        for (ch in s) {
            when {
                ch == '"' -> { inQuotes = !inQuotes; cur.append(ch) }
                !inQuotes && ch == '(' -> { parenDepth++; cur.append(ch) }
                !inQuotes && ch == ')' -> { parenDepth--; cur.append(ch) }
                !inQuotes && parenDepth == 0 && ch == ',' -> {
                    out.add(cur.toString().trim()); cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString().trim())
        return out
    }

    private fun splitTopLevelPlus(s: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var parenDepth = 0
        for (ch in s) {
            when {
                ch == '"' -> { inQuotes = !inQuotes; cur.append(ch) }
                !inQuotes && ch == '(' -> { parenDepth++; cur.append(ch) }
                !inQuotes && ch == ')' -> { parenDepth--; cur.append(ch) }
                !inQuotes && parenDepth == 0 && ch == '+' -> {
                    out.add(cur.toString().trim()); cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString().trim())
        return out
    }

    private fun interpolateVars(text: String, numVars: Map<String, Double>, strVars: Map<String, String>): String {
        return Regex("""'([a-zA-Z_]\w*\$?)'""").replace(text) { m ->
            val k = m.groupValues[1]
            strVars[k] ?: numVars[k]?.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.US, "%.2f", it)
            } ?: ""
        }
    }
}
