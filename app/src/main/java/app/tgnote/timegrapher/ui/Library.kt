package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.beatText
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.full
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.moneyText
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.sinceText
import app.tgnote.timegrapher.core.timeText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.modelName
import app.tgnote.timegrapher.data.movName
import app.tgnote.timegrapher.logic.Average
import app.tgnote.timegrapher.logic.Due
import app.tgnote.timegrapher.logic.Rank
import app.tgnote.timegrapher.logic.Sign
import app.tgnote.timegrapher.logic.byPosition
import app.tgnote.timegrapher.logic.headline
import app.tgnote.timegrapher.logic.healthOf
import app.tgnote.timegrapher.logic.lastWorn
import app.tgnote.timegrapher.logic.serviceOf
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun LibraryTab(wide: Boolean) {
    val m = LocalApp.current
    if (!wide) { WatchRows(null, SIDE) { m.open(Page.OfWatch(it.id)) }; return }
    var pick by remember { mutableStateOf<String?>(null) }; val w = m.watches.find { it.id == pick } ?: m.watch
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val list = (maxWidth * 0.45f).coerceIn(270.dp, 350.dp)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(list)) { WatchRows(w?.id, 12.dp) { pick = it.id } }
            Box(Modifier.fillMaxHeight().width(1.dp).background(Ui.c.line))
            Box(Modifier.weight(1f)) { if (w != null) androidx.compose.runtime.key(w.id) { WatchPage(w, pane = true) } }
        }
    }
}

@Composable
private fun WatchRows(now: String?, side: Dp, onPick: (Watch) -> Unit) {
    val m = LocalApp.current; val ws = m.watches
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Title(tx("보관함"), if (ws.isEmpty()) null else tx("시계 {0}개", m.store.watches.size), side) { IconBtn(Icon.Plus, tx("새 시계 추가"), color = Ui.c.gold, size = 26.dp) { m.addWatch() } }
        if (m.moving != null) Box(Modifier.padding(horizontal = side).padding(bottom = 12.dp)) { NotMoved() }
        if (ws.isEmpty()) { Empty(tx("아직 등록한 시계가 없습니다"), tx("시계를 등록하면 측정 기록, 자세별 오차, 오버홀 시기, 착용 기록이 시계마다 모입니다."), tx("시계 등록하기")) { m.addWatch() }; return@Column }
        Column(Modifier.padding(horizontal = side)) {
            val due = ws.filter { w -> serviceOf(w, m.today)?.let { it.state != Due.OK } == true }
            if (due.isNotEmpty()) { Banner(Tone.WARN, tx("오버홀 시기가 가까웠거나 지난 시계 {0}개", due.size)); Gap(12.dp) }
            Card(pad = PaddingValues(0.dp)) { ws.forEachIndexed { i, w -> if (i > 0) Line(Modifier.padding(start = if (side < SIDE) 68.dp else 82.dp)); WatchRow(w, w.id == now, side < SIDE) { onPick(w) } } }
            val price = ws.sumOf { it.price }
            if (price > 0) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp)) { T(tx("구매가 합계 (시계 {0}개)", ws.count { it.price > 0 }), Ui.t.small, Ui.c.muted, Modifier.weight(1f)); T(moneyText(price.toDouble()), Ui.t.numS, Ui.c.muted) }
            if (m.hidden > 0) { Gap(12.dp); ProLock(tx("무료에서는 시계 {0}개만 보입니다. 나머지 {1}개와 기록은 그대로 보관되어 있습니다.", ws.size, m.hidden), { m.open(Page.Pro) }) }
            else if (!m.pro) { Gap(12.dp); ProLock(tx("프로에서는 시계를 원하는 만큼 등록할 수 있습니다."), { m.open(Page.Pro) }) }
        }
    }
}

@Composable
private fun WatchRow(w: Watch, on: Boolean, narrow: Boolean, onClick: () -> Unit) {
    val m = LocalApp.current; val recs = remember(m.store.log, w.id) { m.recs(w) }
    val head = remember(recs) { headline(recs) }; val health = remember(recs) { healthOf(recs) }; val sv = remember(w, m.today) { serviceOf(w, m.today) }
    Row(Modifier.fillMaxWidth().background(if (on) Ui.c.tint.copy(alpha = 0.7f) else androidx.compose.ui.graphics.Color.Transparent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = if (narrow) 12.dp else 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        WatchPic(w, if (narrow) 44.dp else 52.dp); GapW(if (narrow) 12.dp else 14.dp)
        Column(Modifier.weight(1f)) {
            Fit(w.name, Ui.t.row, max = 2); Gap(2.dp)
            // one line of state, the most important one
            val last = recs.lastOrNull()
            when {
                health != null -> T(tx(if (health.sign == Sign.RECHECK || health.sign == Sign.WIND) "다시 확인 필요" else if (health.strong) "점검 권장" else "평소와 다릅니다"), Ui.t.label, health.tone.ink())
                sv?.state == Due.OVER -> T(tx("오버홀 시기 지남"), Ui.t.label, Ui.c.bad)
                sv?.state == Due.SOON -> T(tx("곧 오버홀 시기"), Ui.t.label, Ui.c.warn)
                last != null -> T(posText(last.pos) + " · " + agoText(Day.of(last.ts), m.today), Ui.t.small, Ui.c.muted)
                else -> T(tx("아직 측정 기록이 없습니다."), Ui.t.small, Ui.c.muted)
            }
        }
        if (head != null) { GapW(10.dp); Column(horizontalAlignment = Alignment.End) { T(rateText(head.rate, 1), Ui.t.num, max = 1); T(tx("초/일"), Ui.t.tiny, Ui.c.muted) } }
    }
}

@Composable
fun Empty(title: String, text: String, button: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Dial("ivory", 124.dp, crown = true); Gap(22.dp); T(title, Ui.t.name, align = TextAlign.Center); Gap(6.dp); T(text, Ui.t.body, Ui.c.muted, Modifier.widthIn(max = 380.dp), TextAlign.Center)
    if (button != null) { Gap(20.dp); Primary(button, icon = Icon.Plus, onClick = onClick) }
}

// ---- one watch ----
@Composable
fun WatchPage(w: Watch, pane: Boolean = false) {
    val m = LocalApp.current; val recs = remember(m.store.log, w.id) { m.recs(w) }; var open by remember { mutableStateOf<Rec?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (pane) Row(Modifier.fillMaxWidth().padding(end = 8.dp, top = 8.dp), Arrangement.End) { IconBtn(Icon.Edit, tx("시계 편집")) { m.open(Page.Form(w.id)) } }
        else TopBar("", { m.back() }) { IconBtn(Icon.Edit, tx("시계 편집")) { m.open(Page.Form(w.id)) } }
        Column(Modifier.weight(1f).fillMaxWidth().then(if (pane) Modifier else Modifier.fadeBelow(20.dp)).verticalScroll(rememberScrollState()).padding(horizontal = SIDE).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 620.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    WatchPic(w, 148.dp, crown = w.photo.isEmpty()); Gap(14.dp)
                    T(w.name, Ui.t.screen, align = TextAlign.Center)
                    val model = w.modelName.takeIf { it.isNotEmpty() && it != w.brand && it != w.name }; val mov = w.movName
                    if (model != null) T(model, Ui.t.small, Ui.c.muted, align = TextAlign.Center)
                    T(listOf(mov, bphText(w.bph), degText(w.la)).filter { it.isNotEmpty() }.joinToString(" · "), Ui.t.small, Ui.c.muted, align = TextAlign.Center); Gap(16.dp)
                    val worn = m.wear.any { it.day == m.today && it.wid == w.id }; val tap = rememberTap()
                    Buttons(Modifier.widthIn(max = 380.dp)) {
                        Primary(tx("측정"), icon = Icon.Mic) { m.measure(w) }
                        Secondary(tx(if (worn) "오늘 착용함" else "오늘 착용"), Modifier.heightIn(min = 54.dp), if (worn) Icon.Check else Icon.Watch, color = if (worn) Ui.c.ok else Ui.c.ink) { tap(); m.toggleWear(m.today, w) }
                    }
                    Gap(18.dp)
                }
                val h = remember(recs) { healthOf(recs) }; if (h != null) { Banner(h.tone, h.title, h.text); Gap(12.dp) }
                if (recs.isEmpty()) Card { T(tx("아직 측정 기록이 없습니다."), Ui.t.bodyB); T(tx("같은 자세로 가끔씩 재 두면 평소 값이 만들어지고, 달라졌을 때 알려 드립니다."), Ui.t.small, Ui.c.muted) }
                else { Summary(headline(recs)!!); Gap(12.dp); Changes(recs); Gap(12.dp); ByPosition(recs) }
                Gap(12.dp); Overhaul(w); Gap(12.dp); WearCard(w); RankCard(w, recs)
                if (w.memo.isNotBlank()) { Gap(12.dp); Card(onClick = { m.open(Page.Form(w.id)) }) { T(tx("메모"), Ui.t.title); Gap(6.dp); T(w.memo.trim()) } }
                val l = m.log.filter { it.wid == w.id }.take(5)
                if (l.isNotEmpty()) { Gap(10.dp); Heading(tx("최근 기록"), action = tx("모두 보기")) { m.showLog(w) }; Card(pad = PaddingValues(0.dp)) { l.forEachIndexed { i, r -> if (i > 0) Line(Modifier.padding(start = 18.dp)); RecLine(r, null) { open = r } } } }
            }
        }
    }
    open?.let { r -> RecordSheet(r.ts) { open = null } }
}

@Composable
private fun Summary(a: Average) = Card {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PosPic(Pos.of(a.pos) ?: Pos.UP, 26.dp, Ui.c.muted, Ui.c.gold); GapW(9.dp); T(posText(a.pos), Ui.t.label, Ui.c.muted, Modifier.weight(1f)); T(if (a.n > 1) tx("최근 {0}회 평균", a.n) else tx("측정 1회"), Ui.t.label, Ui.c.muted)
    }
    Gap(8.dp)
    Row(verticalAlignment = Alignment.Bottom) {
        T(rateText(a.rate), Ui.t.big, max = 1); GapW(8.dp); T(tx("초/일") + (a.spread?.let { "  ± " + fix(it, 2) } ?: ""), Ui.t.label, Ui.c.muted, Modifier.padding(bottom = 8.dp).weight(1f))
    }
    Gap(12.dp); Line(); Gap(12.dp)
    Row(Modifier.fillMaxWidth()) { Stat(tx("진폭"), ampText(a.amp), Modifier.weight(1f), align = Alignment.Start); Stat(tx("비트 에러"), beatText(a.be), Modifier.weight(1f), align = Alignment.Start); Stat(tx("측정 횟수"), tx("{0}회", a.total), Modifier.weight(1f), align = Alignment.Start) }
}

@Composable
private fun Changes(recs: List<Rec>) {
    val m = LocalApp.current; val poss = remember(recs) { recs.groupBy { it.pos }.toList().sortedBy { (p, _) -> Pos.of(p)?.ordinal ?: 99 } }
    var pos by remember { mutableStateOf(recs.last().pos) }; if (poss.none { it.first == pos }) pos = recs.last().pos
    var kind by remember { mutableIntStateOf(0) }
    val same = remember(recs, pos) { recs.filter { it.pos == pos } }
    val l = remember(same, kind) { same.filter { when (kind) { 1 -> it.amp != null; 2 -> it.be != null; else -> true } } }
    var at by remember(l) { mutableIntStateOf(l.lastIndex) }
    Card {
        T(tx("변화"), Ui.t.title); Gap(12.dp)
        Segments(listOf(0 to tx("오차"), 1 to tx("진폭"), 2 to tx("비트 에러")), kind) { kind = it }
        if (poss.size > 1) { Gap(10.dp); Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { for ((p, r) in poss) Chip(posText(p) + "  " + r.size, p == pos) { pos = p } } }
        Gap(14.dp)
        if (l.size < 2) { T(tx("같은 자세로 두 번 이상 재면 변화가 그려집니다."), Ui.t.small, Ui.c.muted); return@Card }
        val r = l[at.coerceIn(l.indices)]
        Row(verticalAlignment = Alignment.Bottom) {
            T(when (kind) { 1 -> ampText(r.amp); 2 -> beatText(r.be); else -> rateText(r.rate) }, Ui.t.num); if (kind == 0) { GapW(6.dp); T(tx("초/일"), Ui.t.tiny, Ui.c.muted, Modifier.padding(bottom = 4.dp)) }
            GapW(10.dp); T(agoText(Day.of(r.ts), m.today) + " · " + timeText(r.ts), Ui.t.small, Ui.c.muted, Modifier.weight(1f).padding(bottom = 3.dp), TextAlign.End)
        }
        Gap(6.dp)
        Trend(remember(l, kind) { l.map { Dot(it.ts, when (kind) { 1 -> it.amp!!; 2 -> it.be!!; else -> it.rate }, it.moved) } }, at, { v -> when (kind) { 1 -> "${v.roundToInt()}°"; 2 -> fix(v, 2); else -> rateText(v, if (v % 1.0 == 0.0) 0 else 1).let { if (v == 0.0) "0" else it } } }, zero = kind == 0, minSpan = when (kind) { 1 -> 30.0; 2 -> 0.3; else -> 4.0 }) { at = it }
    }
}

/** the averages of the positions on one scale: how far the watch's positions are apart */
@Composable
private fun ByPosition(recs: List<Rec>) {
    val m = LocalApp.current; val l = remember(recs) { byPosition(recs) }
    Card {
        T(tx("자세별 평균"), Ui.t.title)
        if (!m.pro) { Gap(10.dp); ProLock(tx("자세마다 얼마나 다른지 한눈에 비교합니다."), { m.open(Page.Pro) }); return@Card }
        T(if (l.size > 1) tx("가장 빠른 자세와 느린 자세의 차이 {0}초", fix(l.maxOf { it.rate } - l.minOf { it.rate }, 1)) else tx("다른 자세로도 재면 자세 차이가 나옵니다."), Ui.t.small, Ui.c.muted); Gap(10.dp)
        val lo = min(0.0, l.minOf { it.rate }); val hi = max(0.0, l.maxOf { it.rate }); val c = Ui.c
        for (a in l) Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            PosPic(Pos.of(a.pos) ?: Pos.UP, 28.dp, Ui.c.muted, Ui.c.gold); GapW(10.dp)
            Column(Modifier.weight(1f)) { Fit(posText(a.pos), Ui.t.label, max = 2); T(tx("{0}회", a.total) + " · " + ampText(a.amp), Ui.t.tiny, Ui.c.muted) }
            Canvas(Modifier.weight(1.25f).height(26.dp).padding(horizontal = 8.dp)) {
                fun x(v: Double) = if (hi == lo) size.width / 2 else ((v - lo) / (hi - lo) * size.width).toFloat()
                val y = size.height / 2
                drawLine(c.line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); drawLine(c.faint, Offset(x(0.0), y - 9.dp.toPx()), Offset(x(0.0), y + 9.dp.toPx()), 1.dp.toPx())
                drawLine(c.gold, Offset(x(0.0), y), Offset(x(a.rate), y), 2.dp.toPx()); drawCircle(c.surface, 7.dp.toPx(), Offset(x(a.rate), y)); drawCircle(c.gold, 5.dp.toPx(), Offset(x(a.rate), y))
            }
            Fit(rateText(a.rate, 1), Ui.t.numS, modifier = Modifier.width(56.dp), align = TextAlign.End)
        }
    }
}

@Composable
private fun Overhaul(w: Watch) {
    val m = LocalApp.current; val s = remember(w, m.today) { serviceOf(w, m.today) }
    Card(onClick = if (s == null) ({ m.open(Page.Form(w.id)) }) else null) {
        T(tx("오버홀"), Ui.t.title)
        if (s == null) { T(tx("구매일이나 마지막 오버홀 날짜를 넣으면 다음 시기를 알려 드립니다."), Ui.t.small, Ui.c.muted); Gap(8.dp); T(tx("날짜 넣기"), Ui.t.label, Ui.c.gold); return@Card }
        Gap(4.dp); T(s.text, Ui.t.bodyB, s.tone.ink()); Gap(10.dp); Meter(s.part, color = if (s.state == Due.OK) Ui.c.brass else s.tone.ink()); Gap(12.dp)
        for ((n, d) in listOf(tx("구매") to w.bought, tx("스탬핑") to w.stamp, tx("최근 오버홀") to w.service)) if (d != null) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            val ago = if (d <= m.today) tx("{0} 경과", sinceText(d, m.today)) else ""
            Fit(n, Ui.t.small, Ui.c.muted, Modifier.weight(1f), max = 2); GapW(8.dp)
            if (bigText) Column(horizontalAlignment = Alignment.End) { T(d.full, Ui.t.small); if (ago.isNotEmpty()) T(ago, Ui.t.small, Ui.c.muted) } else { T(d.full, Ui.t.small); if (ago.isNotEmpty()) { GapW(8.dp); T(ago, Ui.t.small, Ui.c.muted) } }
        }
    }
}

@Composable
private fun WearCard(w: Watch) {
    val m = LocalApp.current; val days = remember(m.store.wear, w.id) { m.store.wear.filter { it.wid == w.id }.map { it.day } }; val last = lastWorn(m.store.wear, w.id)
    Card(onClick = { m.pages.clear(); m.tab = Tab.WEAR }) {
        T(tx("착용"), Ui.t.title); Gap(10.dp)
        Row(Modifier.fillMaxWidth()) {
            Stat(tx("이번 달"), tx("{0}회", days.count { it.firstOfMonth == m.today.firstOfMonth }), Modifier.weight(1f), align = Alignment.Start); Stat(tx("전체"), tx("{0}회", days.size), Modifier.weight(1f), align = Alignment.Start)
            Stat(tx("마지막 착용"), last?.let { agoText(it, m.today) } ?: "—", Modifier.weight(1.3f), align = Alignment.Start)
        }
    }
}

private class Loaded(val rank: Rank?, val failed: Boolean)
/** among others with the same model or movement (only while sharing is on) */
@Composable
private fun RankCard(w: Watch, recs: List<Rec>) {
    val m = LocalApp.current; val last = recs.lastOrNull { Pos.of(it.pos) != null }; if (!m.share.on || last == null) return
    val state by produceState<Loaded?>(null, w.id, last.ts, last.shared) { value = try { Loaded(m.share.rank(w, last), false) } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; Loaded(null, true) } }
    Gap(12.dp)
    Card(onClick = { m.open(Page.Stats) }) {
        T(tx("같은 시계들 사이에서"), Ui.t.title); val s = state; val r = s?.rank
        when {
            s == null -> T(tx("통계를 불러오는 중…"), Ui.t.small, Ui.c.muted)
            r == null -> T(tx(if (s.failed) "통신하지 못했습니다. 잠시 후 다시 시도해 주세요." else "아직 비교할 값이 없습니다."), Ui.t.small, Ui.c.muted)
            else -> {
                T(r.label + " · " + tx(if (r.flat) "눕힌 자세" else "세운 자세") + " · " + tx("{0}명", intText(r.n)), Ui.t.small, Ui.c.muted); Gap(10.dp)
                if (!r.mine) T(tx("내 기록은 아직 없습니다. 신호가 또렷한 측정을 저장하면 올라갑니다."), Ui.t.small)
                else {
                    fun top(v: Int?) = if (v == null) "—" else if (!r.ready && r.n <= 1) tx("1위") else tx("상위 {0}%", v)
                    Row { Stat(tx("진폭"), top(r.topAmp), Modifier.weight(1f), align = Alignment.Start); Stat(tx("비트 에러"), top(r.topBe), Modifier.weight(1f), align = Alignment.Start) }
                }
                if (r.ready) { Gap(8.dp); T(tx("전체 가운데 값: 진폭 {0} · 비트 에러 {1}", ampText(r.amp), beatText(r.be)), Ui.t.small, Ui.c.muted) } else { Gap(8.dp); T(tx("5명이 모이기 전까지는 참고용입니다."), Ui.t.small, Ui.c.muted) }
            }
        }
    }
}
