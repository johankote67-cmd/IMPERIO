package com.imperio.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

private enum class Mode(val label: String) { LAND("TIERRA"), SHIP("BARCO"), PLANE("AVIÓN"), BOMB("BOMBA") }
private data class Vec3(val x: Float, val y: Float, val z: Float)
private data class Territory(val id: Int, val point: Vec3, var owner: Int, var troops: Int, val neighbors: MutableList<Int> = mutableListOf())
private data class Projectile(val from: Int, val to: Int, val owner: Int, var progress: Float = 0f)

private val colors = listOf(
    Color(0xFFB8C2D1), Color(0xFF238BE6), Color(0xFFE64B4B), Color(0xFF35B86B),
    Color(0xFFFFC247), Color(0xFF9B59B6), Color(0xFF16A6A1), Color(0xFFE67E22),
    Color(0xFFEC407A), Color(0xFF78909C), Color(0xFF8BC34A), Color(0xFF5C6BC0),
    Color(0xFFD4AC0D), Color(0xFF00ACC1), Color(0xFF8D6E63), Color(0xFF7CB342),
    Color(0xFFAB47BC), Color(0xFFEF5350), Color(0xFF26A69A), Color(0xFF202020)
)

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = 5894 or 1024 or 512
        setContent { MaterialTheme { ImperioGame() } }
    }
}

@Composable
private fun ImperioGame() {
    var empireCount by remember { mutableIntStateOf(6) }
    var difficulty by remember { mutableIntStateOf(1) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Configura la partida y pulsa COMENZAR.") }
    var mode by remember { mutableStateOf(Mode.LAND) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0.12f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var revision by remember { mutableIntStateOf(0) }
    var bombCd by remember { mutableIntStateOf(0) }
    var shipCd by remember { mutableIntStateOf(0) }
    var planeCd by remember { mutableIntStateOf(0) }
    val lands = remember { mutableStateListOf<Territory>() }
    val shots = remember { mutableStateListOf<Projectile>() }
    val selected = remember { mutableStateListOf<Int>() }

    fun newGame() {
        lands.clear(); lands.addAll(makeWorld(empireCount))
        shots.clear(); selected.clear()
        result = ""; bombCd = 0; shipCd = 0; planeCd = 0
        yaw = 0f; pitch = 0.12f; zoom = 1f
        message = "Selecciona tus territorios azules y después un objetivo."
        running = true; revision++
    }

    fun attack(targetId: Int) {
        if (selected.isEmpty()) { message = "Primero selecciona territorios azules."; return }
        val target = lands[targetId]
        if (target.owner == 1) { message = "Selecciona un territorio rival."; return }
        val sources = selected.map { lands[it] }.filter { it.owner == 1 && it.troops > 1 }
        if (sources.isEmpty()) { message = "No hay tropas disponibles."; selected.clear(); return }
        when (mode) {
            Mode.LAND -> {
                val adjacent = sources.filter { targetId in it.neighbors }
                if (adjacent.isEmpty()) { message = "Por tierra solo puedes atacar territorios vecinos."; return }
                launch(adjacent, targetId, 1f, shots)
            }
            Mode.SHIP -> {
                if (shipCd > 0) { message = "Barco recargando: ${shipCd}s"; return }
                launch(sources, targetId, 1f, shots); shipCd = 10
            }
            Mode.PLANE -> {
                if (planeCd > 0) { message = "Avión recargando: ${planeCd}s"; return }
                target.troops = (target.troops - 10).coerceAtLeast(0)
                launch(sources, targetId, 1.5f, shots); planeCd = 25
            }
            Mode.BOMB -> {
                if (bombCd > 0) { message = "Bomba recargando: ${bombCd}s"; return }
                val nearest = sources.minByOrNull { dist(it.point, target.point) } ?: return
                target.troops = (target.troops - 20).coerceAtLeast(0)
                shots.add(Projectile(nearest.id, targetId, 1, 0.05f)); bombCd = 40
            }
        }
        selected.clear()
        message = when (mode) {
            Mode.LAND -> "Ataque terrestre lanzado."
            Mode.SHIP -> "Barco enviado. Recarga: 10 segundos."
            Mode.PLANE -> "Ataque aéreo: -10 tropas y 50% más proyectiles."
            Mode.BOMB -> "Bomba lanzada: -20 tropas. Recarga: 40 segundos."
        }
        revision++
    }

    LaunchedEffect(running, difficulty) {
        if (!running) return@LaunchedEffect
        var aiTicks = 0
        var secondTicks = 0
        var growthTicks = 0
        while (true) {
            delay(50)
            shots.toList().forEach { shot ->
                shot.progress += 0.018f
                if (shot.progress >= 1f) {
                    val target = lands.getOrNull(shot.to)
                    if (target != null) {
                        if (target.owner == shot.owner) target.troops = (target.troops + 1).coerceAtMost(999)
                        else {
                            target.troops--
                            if (target.troops < 0) { target.owner = shot.owner; target.troops = 1 }
                        }
                    }
                    shots.remove(shot)
                }
            }
            growthTicks++
            if (growthTicks >= 50) {
                growthTicks = 0
                lands.forEach { if (it.owner != 0 && it.troops < 999) it.troops++ }
            }
            aiTicks++; secondTicks++
            if (secondTicks >= 20) {
                secondTicks = 0
                if (bombCd > 0) bombCd--
                if (shipCd > 0) shipCd--
                if (planeCd > 0) planeCd--
            }
            val interval = when (difficulty) { 0 -> 52; 1 -> 32; else -> 20 }
            if (aiTicks >= interval) {
                aiTicks = 0
                lands.filter { it.owner in 2..empireCount && it.troops >= 7 }
                    .shuffled().take(if (difficulty == 2) 5 else 3).forEach { source ->
                        val target = source.neighbors.map { lands[it] }
                            .filter { it.owner != source.owner && it.troops < source.troops }
                            .minByOrNull { it.troops }
                        if (target != null && Random.nextFloat() < if (difficulty == 0) 0.22f else 0.42f)
                            launch(listOf(source), target.id, 1f, shots)
                    }
            }
            if (lands.none { it.owner == 1 } && shots.none { it.owner == 1 }) {
                result = "DERROTA"; message = "Tu imperio ha sido eliminado."; running = false
            } else if (lands.none { it.owner in 2..empireCount }) {
                result = "VICTORIA"; message = "Has conquistado todos los imperios rivales."; running = false
            }
            revision++
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF071321)).padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("IMPERIO", color = Color(0xFFFFD166), fontSize = 24.sp)
            Text(if (lands.isEmpty()) "ESTRATEGIA GLOBAL" else "TERRITORIOS: ${lands.count { it.owner == 1 }}  •  SELECCIÓN: ${selected.size}", color = Color.White, fontSize = 12.sp)
            if (running) Button(onClick = { running = false; result = "PAUSA"; message = "Partida pausada." }) { Text("PAUSAR") }
            else Button(onClick = { newGame() }) { Text(if (lands.isEmpty()) "COMENZAR" else "NUEVA PARTIDA") }
        }
        if (lands.isEmpty()) {
            Text("Número de imperios: $empireCount", color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(4, 6, 8, 10, 12, 16, 20).forEach { n ->
                    FilterChip(selected = empireCount == n, onClick = { empireCount = n }, label = { Text("$n") })
                }
            }
            Text("Dificultad", color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("FÁCIL", "NORMAL", "DIFÍCIL").forEachIndexed { i, label ->
                    FilterChip(selected = difficulty == i, onClick = { difficulty = i }, label = { Text(label) })
                }
            }
            Text("500 territorios • 20 colores disponibles • Partida sin conexión", color = Color.LightGray, fontSize = 12.sp)
        }
        if (lands.isNotEmpty()) {
            val frameVersion = revision
            val currentYaw by rememberUpdatedState(yaw)
            val currentPitch by rememberUpdatedState(pitch)
            val currentZoom by rememberUpdatedState(zoom)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Canvas(Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            yaw += drag.x / size.width * 3.4f
                            pitch = (pitch + drag.y / size.height * 2.4f).coerceIn(-1.25f, 1.25f)
                            revision++
                        }
                    }
                    .pointerInput(running, mode, selected.toList()) {
                        detectTapGestures { tap ->
                            if (!running) return@detectTapGestures
                            val pts = project(lands, size.width.toFloat(), size.height.toFloat(), currentYaw, currentPitch, currentZoom)
                            val hit = pts.indices.filter { pts[it] != null }
                                .minByOrNull { i -> hypot(pts[i]!!.x - tap.x, pts[i]!!.y - tap.y) }
                                ?.takeIf { hypot(pts[it]!!.x - tap.x, pts[it]!!.y - tap.y) < 23f * currentZoom }
                            if (hit != null) {
                                if (lands[hit].owner == 1) {
                                    if (hit in selected) selected.remove(hit) else selected.add(hit)
                                    message = "${selected.size} territorios seleccionados."
                                } else attack(hit)
                                revision++
                            }
                        }
                    }) {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    val radius = min(size.width, size.height) * 0.39f * zoom
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF1B6594), Color(0xFF06101D)), Offset(cx, cy), radius), radius, Offset(cx, cy))
                    drawCircle(Color(0xFF4DA6D8), radius, Offset(cx, cy), style = Stroke(2f))
                    val pts = project(lands, size.width, size.height, yaw, pitch, zoom)
                    lands.forEachIndexed { i, territory ->
                        val p = pts[i] ?: return@forEachIndexed
                        val r = (3.2f + sqrt(territory.troops.toFloat()) * 0.20f) * zoom
                        drawCircle(factionColor(territory.owner), r, p)
                        drawCircle(if (i in selected) Color.White else Color(0x9907192B), r, p, style = Stroke(if (i in selected) 2.5f else 0.8f))
                    }
                    shots.forEach { shot ->
                        val a = pts.getOrNull(shot.from) ?: return@forEach
                        val b = pts.getOrNull(shot.to) ?: return@forEach
                        val f = shot.progress.coerceIn(0f, 1f)
                        val p = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f - sin(f * PI).toFloat() * 20f)
                        drawLine(Color(0x99FFFFFF), a, p, 1.8f)
                        drawCircle(Color.White, 3.5f, p)
                        drawCircle(factionColor(shot.owner), 2f, p)
                    }
                }
                Row(Modifier.align(Alignment.BottomEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = { zoom = (zoom / 1.2f).coerceAtLeast(0.7f); revision++ }) { Text("−") }
                    Button(onClick = { zoom = (zoom * 1.2f).coerceAtMost(2.7f); revision++ }) { Text("+") }
                    Button(onClick = { selected.clear(); selected.addAll(lands.filter { it.owner == 1 }.map { it.id }); revision++ }) { Text("TODOS") }
                }
                if (result.isNotEmpty()) {
                    Surface(Modifier.align(Alignment.Center), color = Color(0xEE10263A)) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(result, color = Color(0xFFFFD166), fontSize = 26.sp)
                            Text(message, color = Color.White)
                            Button(onClick = { newGame() }) { Text("VOLVER A JUGAR") }
                        }
                    }
                }
            }
            Text(message, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Mode.values().forEach { m ->
                    Button(onClick = { mode = m; message = when (m) {
                        Mode.LAND -> "Tierra: solo territorios vecinos."
                        Mode.SHIP -> "Barco: ataque a cualquier territorio. Recarga 10 s."
                        Mode.PLANE -> "Avión: -10 tropas y 50% más proyectiles. Recarga 25 s."
                        Mode.BOMB -> "Bomba: -20 tropas. Recarga 40 s."
                    } }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = if (mode == m) Color(0xFF9A6B20) else Color(0xFF1D3557))) {
                        Text(m.label, fontSize = 10.sp)
                    }
                }
            }
            Text("BARCO ${shipCd}s  •  AVIÓN ${planeCd}s  •  BOMBA ${bombCd}s", color = Color.LightGray, fontSize = 10.sp)
        }
    }
}

private fun factionColor(owner: Int): Color =
    if (owner <= 0) Color(0xFF607080) else colors[(owner - 1).coerceIn(0, colors.lastIndex)]

private fun makeWorld(empireCount: Int): List<Territory> {
    val count = 500
    val points = (0 until count).map { i ->
        val y = 1f - 2f * (i + 0.5f) / count
        val r = sqrt(1f - y * y); val a = i * 2.3999632f
        Vec3(r * cos(a), y, r * sin(a))
    }
    val result = points.mapIndexed { i, p ->
        val sector = ((atan2(p.z, p.x) + PI) / (2.0 * PI) * empireCount).toInt().coerceIn(0, empireCount - 1)
        Territory(i, p, sector + 1, Random.nextInt(4, 13))
    }
    result.forEach { t ->
        t.neighbors.addAll(result.asSequence().filter { it.id != t.id }.sortedBy { dist(t.point, it.point) }.take(6).map { it.id })
    }
    result.filter { it.owner == 1 }.shuffled().take(5).forEach { it.troops = 25 }
    return result
}

private fun dist(a: Vec3, b: Vec3): Float =
    (a.x - b.x).pow(2) + (a.y - b.y).pow(2) + (a.z - b.z).pow(2)

private fun project(lands: List<Territory>, w: Float, h: Float, yaw: Float, pitch: Float, zoom: Float): List<Offset?> {
    val r = min(w, h) * 0.39f * zoom
    val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
    return lands.map { t ->
        val x = t.point.x * cy + t.point.z * sy
        val z0 = t.point.z * cy - t.point.x * sy
        val y = t.point.y * cp - z0 * sp
        val z = t.point.y * sp + z0 * cp
        if (z < -0.05f) null else Offset(w / 2f + x * r, h / 2f - y * r)
    }
}

private fun launch(sources: List<Territory>, target: Int, factor: Float, shots: MutableList<Projectile>) {
    sources.forEach { source ->
        if (source.troops <= 1) return@forEach
        val count = source.troops - 1
        source.troops = 1
        repeat((count * factor).toInt().coerceIn(1, 120)) {
            shots.add(Projectile(source.id, target, source.owner, Random.nextFloat() * 0.12f))
        }
    }
}
