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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

private enum class Mode(val title: String) { TIERRA("TIERRA"), BARCO("BARCO"), AVION("AVIÓN"), BOMBA("BOMBA") }
private data class Vec(val x: Float, val y: Float, val z: Float)
private data class Land(val id: Int, val p: Vec, var owner: Int, var troops: Int, val neighbors: MutableList<Int> = mutableListOf())
private data class Shot(val from: Int, val to: Int, val owner: Int, var t: Float = 0f)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); window.decorView.systemUiVisibility = 5894 or 1024 or 512; setContent { GameScreen() } }
}

@Composable private fun GameScreen() {
 val palette = listOf(Color(0xFFB8C2D1), Color(0xFF238BE6), Color(0xFFE64B4B), Color(0xFF35B86B), Color(0xFFFFC247))
 val lands = remember { mutableStateListOf<Land>().apply { addAll(world()) } }
 val shots = remember { mutableStateListOf<Shot>() }
 val chosen = remember { mutableStateListOf<Int>() }
 var mode by remember { mutableStateOf(Mode.TIERRA) }
 var yaw by remember { mutableFloatStateOf(0f) }; var pitch by remember { mutableFloatStateOf(.1f) }; var zoom by remember { mutableFloatStateOf(1f) }
 var message by remember { mutableStateOf("Selecciona territorios azules y después un objetivo.") }
 LaunchedEffect(Unit) { while (true) { delay(16); shots.toList().forEach { it.t += .022f; if (it.t >= 1f) { val dst = lands[it.to]; if (dst.owner == it.owner) dst.troops++ else { dst.troops--; if (dst.troops < 0) { dst.owner = it.owner; dst.troops = 1 } }; shots.remove(it) } }; lands.filter { it.owner != 0 }.forEach { if (it.troops < 999) it.troops++ }; if (Random.nextFloat() < .015f) { val enemies = lands.filter { it.owner in 2..4 && it.troops > 8 }; enemies.forEach { e -> val target = e.neighbors.firstOrNull { lands[it].owner != e.owner }; if (target != null && Random.nextFloat() < .12f) fire(listOf(e.id), target, lands, shots) } } } }
 Column(Modifier.fillMaxSize().background(Color(0xFF071321)).padding(8.dp)) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Text("IMPERIO", color = Color(0xFFFFD166), fontSize = 23.sp); Text("GLOBO ESTRATÉGICO  •  " + lands.count { it.owner == 1 } + " territorios", color = Color.White); Button(onClick = { lands.clear(); lands.addAll(world()); shots.clear(); chosen.clear(); message = "Nuevo mundo." }) { Text("NUEVO MUNDO") } }
  Box(Modifier.weight(1f).fillMaxWidth()) {
   Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectDragGestures { c, d -> c.consume(); yaw += d.x / size.width * 3f; pitch = (pitch + d.y / size.height * 2f).coerceIn(-1.2f, 1.2f) } }.pointerInput(mode, chosen.toList(), yaw, pitch, zoom) { detectTapGestures { tap -> val pts = project(lands, size.width, size.height, yaw, pitch, zoom); val hit = pts.indices.filter { pts[it] != null }.minByOrNull { i -> hypot(pts[i]!!.x - tap.x, pts[i]!!.y - tap.y) }?.takeIf { hypot(pts[it]!!.x - tap.x, pts[it]!!.y - tap.y) < 26f * zoom }; if (hit != null) { val dst = lands[hit]; if (mode == Mode.BOMBA) { dst.troops = (dst.troops - 20).coerceAtLeast(0); message = "Bomba: -20 tropas." } else if (dst.owner == 1) { if (hit in chosen) chosen.remove(hit) else chosen.add(hit); message = chosen.size.toString() + " territorios seleccionados." } else { val valid = chosen.filter { mode != Mode.TIERRA || lands[it].neighbors.contains(hit) }; if (valid.isNotEmpty()) { if (mode == Mode.AVION) dst.troops = (dst.troops - 10).coerceAtLeast(0); fire(valid, hit, lands, shots, if (mode == Mode.AVION) 1.5f else 1f); chosen.clear(); message = "Ataque lanzado: bolitas en vuelo." } else message = "Selecciona territorios propios y un objetivo válido." } } } }) {
    val cx = size.width/2; val cy = size.height/2; val r = min(size.width,size.height)*.39f*zoom
    drawCircle(Brush.radialGradient(listOf(Color(0xFF1B6594),Color(0xFF06101D)), Offset(cx,cy), r),r,Offset(cx,cy)); drawCircle(Color(0xFF4DA6D8),r,Offset(cx,cy),style=Stroke(2f))
    val pts = project(lands,size.width,size.height,yaw,pitch,zoom)
    lands.forEachIndexed { i,t -> val p=pts[i] ?: return@forEachIndexed; val rad=(3.5f+sqrt(t.troops.toFloat())*.22f)*zoom; drawCircle(palette[t.owner],rad,p); drawCircle(if(i in chosen) Color.White else Color(0x9907192B),rad,p,style=Stroke(if(i in chosen) 2.5f else .8f)) }
    shots.forEach { s -> val a=pts[s.from] ?: return@forEach; val b=pts[s.to] ?: return@forEach; val f=s.t.coerceIn(0f,1f); val p=Offset(a.x+(b.x-a.x)*f,a.y+(b.y-a.y)*f-sin(f*PI).toFloat()*22f); drawLine(Color(0x99FFFFFF),a,p,2f); drawCircle(Color.White,4f,p); drawCircle(palette[s.owner],2.5f,p) }
   }
   Row(Modifier.align(Alignment.BottomEnd), horizontalArrangement = Arrangement.spacedBy(4.dp)) { Button(onClick={zoom=(zoom/1.2f).coerceAtLeast(.65f)}){Text("−")}; Button(onClick={zoom=(zoom*1.2f).coerceAtMost(2.5f)}){Text("+")}; Button(onClick={chosen.clear();chosen.addAll(lands.filter{it.owner==1}.map{it.id})}){Text("TODOS")} }
  }
  Text(message,color=Color.White,fontSize=12.sp,modifier=Modifier.padding(4.dp))
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){ Mode.entries.forEach { m -> Button(onClick={mode=m;message=when(m){Mode.TIERRA->"Ataque terrestre a territorios vecinos.";Mode.BARCO->"Modo barco seleccionado.";Mode.AVION->"Avión: -10 tropas y 50% más bolitas.";Mode.BOMBA->"Bomba: reduce 20 tropas."}},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=if(mode==m) Color(0xFF9A6B20) else Color(0xFF1D3557))){Text(m.title,fontSize=11.sp)} } }
 }
}

private fun world(): List<Land> {
 val pts=(0 until 500).map { i -> val y=1f-2f*(i+.5f)/500; val r=sqrt(1f-y*y); val a=i*2.3999632f; Vec(r*cos(a),y,r*sin(a)) }
 val out=pts.mapIndexed { i,p -> val owner=when { p.x>.55f->1; p.x<-.55f->2; p.z>.55f->3; else->4 }; Land(i,p,owner,Random.nextInt(3,13)) }
 out.forEach { t -> t.neighbors.addAll(out.asSequence().filter{it.id!=t.id}.sortedBy{(it.p.x-t.p.x).pow(2)+(it.p.y-t.p.y).pow(2)+(it.p.z-t.p.z).pow(2)}.take(6).map{it.id}) }
 out.filter{it.owner==1}.take(5).forEach{it.troops=25}; return out
}
private fun project(ts:List<Land>,w:Float,h:Float,yaw:Float,pitch:Float,zoom:Float):List<Offset?> { val r=min(w,h)*.39f*zoom; return ts.map { val v=it.p; val x=v.x*cos(yaw)+v.z*sin(yaw); val z0=v.z*cos(yaw)-v.x*sin(yaw); val y=v.y*cos(pitch)-z0*sin(pitch); val z=v.y*sin(pitch)+z0*cos(pitch); if(z<-.05f)null else Offset(w/2+x*r,h/2-y*r) } }
private fun fire(ids:List<Int>,target:Int,lands:List<Land>,shots:MutableList<Shot>,factor:Float=1f) { ids.forEach { id -> val src=lands[id]; if(src.troops<1)return@forEach; val n=src.troops; src.troops=0; repeat((n*factor).toInt().coerceIn(1,100)) { shots.add(Shot(id,target,src.owner,Random.nextFloat()*.15f)) } } }
