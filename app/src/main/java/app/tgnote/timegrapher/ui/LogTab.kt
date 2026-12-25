package app.tgnote.timegrapher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.beatText
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.full
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.monthTitle
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.timeText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.logic.SNR_MIN
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val WIDTH = Modifier.widthIn(max = 660.dp).fillMaxWidth()

@Composable
fun LogTab() {
    val m = LocalApp.current; val w = m.watches.find { it.id == m.logOf }; var open by remember { mutableStateOf<Long?>(null) }
    val all = m.log; val l = if (w == null) all else all.filter { it.wid == w.id }
    val by = remember(l) { l.groupBy { Day.of(it.ts).firstOfMonth }.toList() }; val names = remember(m.watches) { m.watches.associateBy { it.id } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Box(WIDTH) { Title(tx("기록"), if (l.isEmpty()) null else tx("측정 {0}회", l.size)) } }
        if (all.isNotEmpty() || m.wear.isNotEmpty()) item { MonthlyRow(WIDTH.padding(horizontal = SIDE).padding(bottom = 10.dp)) }
        if (m.watches.size > 1 && all.isNotEmpty()) item {
            Row(WIDTH.horizontalScroll(rememberScrollState()).padding(horizontal = SIDE).padding(bottom = 6.dp), Arrangement.spacedBy(7.dp)) {
                Chip(tx("전체"), w == null) { m.logOf = null }
                for (x in m.watches) if (all.any { it.wid == x.id }) Chip(x.name, w == x, lead = { WatchPic(x, 28.dp) }) { m.logOf = x.id }
            }
        }
        if (l.isEmpty()) item { Empty(tx("아직 저장한 측정이 없습니다"), tx("측정이 끝난 뒤 '기록에 저장'을 누르면 여기에 날짜순으로 쌓입니다.")) }
        for ((month, rs) in by) {
            item(key = "m${month.n}") { T(month.monthTitle, Ui.t.title, modifier = WIDTH.padding(start = SIDE + 4.dp, top = 16.dp, bottom = 8.dp)) }
            items(rs, key = { it.ts }) { r ->
                val first = r === rs.first(); val last = r === rs.last(); val shape: Shape = RoundedCornerShape(if (first) 20.dp else 0.dp, if (first) 20.dp else 0.dp, if (last) 20.dp else 0.dp, if (last) 20.dp else 0.dp); val c = Ui.c
                Box(Modifier.animateItem().then(WIDTH).padding(horizontal = SIDE).clip(shape).background(Ui.c.surface)) {
                    Swipe({ m.delete(r) }) {
                        Box(Modifier.background(Ui.c.surface).drawBehind { if (!last) drawLine(c.line, Offset(18.dp.toPx(), size.height), Offset(size.width, size.height), 1.dp.toPx()) }) {
                            RecLine(r, if (w == null) names[r.wid] ?: Watch(id = "", name = watchText(r, null)) else null) { open = r.ts }
                        }
                    }
                }
            }
        }
        if (m.lockedRecords > 0) item { ProLock(tx("다른 시계의 기록 {0}개는 그대로 보관되어 있습니다. 프로에서 모두 보입니다.", m.lockedRecords), { m.open(Page.Pro) }, WIDTH.padding(horizontal = SIDE).padding(top = 16.dp)) }
        if (l.isNotEmpty()) item { T(tx("왼쪽으로 밀면 지울 수 있습니다. 기록은 이 휴대폰에만 저장됩니다."), Ui.t.small, Ui.c.muted, WIDTH.padding(horizontal = SIDE + 4.dp, vertical = 14.dp)) }
    }
    open?.let { RecordSheet(it) { open = null } }
}

/** swipe left past a third to delete; there is an undo in the message that follows */
@Composable
private fun Swipe(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); var w by remember { mutableStateOf(1) }; val del = tx("이 기록 삭제"); val tap = rememberTap()
    Box(Modifier.fillMaxWidth().onSizeChanged { w = it.width }.semantics { customActions = listOf(CustomAccessibilityAction(del) { onDelete(); true }) }) {
        if (x.value < 0f) Row(Modifier.matchParentSize().background(Ui.c.badBg).padding(end = 22.dp), Arrangement.End, Alignment.CenterVertically) { T(tx("삭제"), Ui.t.label, Ui.c.bad); GapW(8.dp); Ic(Icon.Trash, size = 20.dp, color = Ui.c.bad) }
        Box(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.draggable(rememberDraggableState { d -> scope.launch { val was = x.value; x.snapTo((was + d).coerceIn(-w.toFloat(), 0f)); if (was > -w / 3f && x.value <= -w / 3f) tap() } }, Orientation.Horizontal, onDragStopped = { v -> if (x.value < -w / 3f || v < -2200f && x.value < -w / 12f) { x.animateTo(-w.toFloat()); onDelete(); x.snapTo(0f) } else x.animateTo(0f) })) { content() }
    }
}

/** one record: all its values, a wrong watch or position corrected, or deleted */
@Composable
fun RecordSheet(ts: Long, onClose: () -> Unit) {
    val m = LocalApp.current; val r = m.store.log.find { it.ts == ts }; if (r == null) { LaunchedEffect(Unit) { onClose() }; return }
    val w = m.store.watch(r.wid); val d = Day.of(r.ts); var image by remember { mutableStateOf(false) }; var pick by remember { mutableStateOf(false) }
    if (image) { ReportSheet(r, w) { image = false }; return }
    if (pick) { WatchList(r.wid, { pick = false }) { if (it.id != r.wid) { onClose(); m.reassign(r, it) } }; return }
    Sheet(null, onClose) {
        Column(Modifier.padding(horizontal = 22.dp).padding(top = 4.dp)) {
            val other = m.watches.any { it.id != r.wid }
            Row(Modifier.clip(RoundedCornerShape(14.dp)).then(if (other) Modifier.clickable(role = Role.Button, onClickLabel = tx("시계 바꾸기")) { pick = true } else Modifier).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                WatchPic(w, 46.dp); GapW(14.dp); Column(Modifier.weight(1f)) { T(watchText(r, w), Ui.t.title); T(d.full + " · " + timeText(r.ts), Ui.t.small, Ui.c.muted) }
                if (other) { GapW(10.dp); T(tx("시계 바꾸기"), Ui.t.label, Ui.c.gold) }
            }
            Gap(16.dp)
            Row(verticalAlignment = Alignment.Bottom) { T(rateText(r.rate), Ui.t.big, max = 1); GapW(8.dp); T(tx("초/일") + (r.rateErr?.let { "  ± " + fix(it, 2) } ?: ""), Ui.t.label, Ui.c.muted, Modifier.padding(bottom = 8.dp)) }
            Gap(10.dp)
            Row { Stat(tx("진폭"), ampText(r.amp), Modifier.weight(1f), align = Alignment.Start); Stat(tx("비트 에러"), beatText(r.be), Modifier.weight(1f), align = Alignment.Start); Stat(tx("진동수"), r.bph?.let(::intText) ?: "—", Modifier.weight(1f), align = Alignment.Start) }
            Gap(12.dp)
            val more = listOfNotNull(r.snr?.let { tx("신호 대 잡음비") + " $it" }, r.dur?.let { tx("{0}초 측정", it) }, r.la?.let { tx("리프트 앵글") + " " + degText(it) }); if (more.isNotEmpty()) T(more.joinToString(" · "), Ui.t.small, Ui.c.muted)
            if (r.moved) { Gap(10.dp); Banner(Tone.WARN, tx("측정 중 시계가 움직인 기록이라 평균과 통계에서 뺍니다.")) }
            else if ((r.snr ?: SNR_MIN) < SNR_MIN) { Gap(10.dp); Banner(Tone.NOTE, tx("소리가 약한 기록이라 평소 값과의 비교와 통계에서 뺍니다.")) }
            Gap(18.dp); T(tx("자세"), Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 8.dp))
            PosGrid(Pos.of(r.pos)) { p -> m.store.update(ts) { it.copy(pos = p.key) } }
            Gap(14.dp); Buttons { TextBtn(tx("결과 이미지"), icon = Icon.Image) { image = true }; TextBtn(tx("이 기록 삭제"), color = Ui.c.bad, icon = Icon.Trash) { onClose(); m.delete(r) } }
        }
    }
}
