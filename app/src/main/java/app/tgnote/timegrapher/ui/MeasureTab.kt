package app.tgnote.timegrapher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.beatText
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.shortWeek
import app.tgnote.timegrapher.core.timeText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.logic.SNR_MIN
import app.tgnote.timegrapher.logic.headline
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Composable
fun MeasureTab(wide: Boolean) {
    val m = LocalApp.current
    var settings by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 52.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            T("WATCH NOTE", Ui.t.mark, Ui.c.gold, Modifier.weight(1f), TextAlign.Center)
            IconBtn(Icon.Help, tx("잘 재는 법"), color = Ui.c.muted) { m.open(Page.Help) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // the dial takes what the rest leaves
            val worn = m.wear.any { it.day == m.today }; val rest = if (wide) (if (m.watches.isEmpty()) 230 else if (worn) 176 else 292) else if (m.watches.isEmpty()) 598 else if (worn) 528 else 618
            val dial = (maxHeight - rest.dp).coerceIn(if (wide) 120.dp else 132.dp, 248.dp)
            if (wide) Row(Modifier.fillMaxSize().padding(horizontal = SIDE), Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) { Today(); Chooser(dial, true) }
                Column(Modifier.weight(1f).widthIn(max = 420.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 20.dp)) { Positions(); Gap(20.dp); Start { settings = true }; Gap(12.dp); Recent() }
            } else Column(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxWidth().fadeBelow().verticalScroll(rememberScrollState())) {
                    Box(Modifier.padding(horizontal = SIDE)) { Today() }
                    Chooser(dial, false)
                    Box(Modifier.padding(horizontal = SIDE)) { Positions() }
                    Gap(14.dp)
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = SIDE)) { Start { settings = true } }
            }
        }
    }
    if (settings) MeasureSettings { settings = false }
}

// ---- which watch is on the wrist today ----
@Composable
private fun Today() {
    val m = LocalApp.current; if (m.watches.isEmpty()) return
    val worn = m.watches.filter { w -> m.wear.any { it.day == m.today && it.wid == w.id } }
    var open by remember(m.today) { mutableStateOf(false) }; val tap = rememberTap()
    val all = open || worn.isEmpty()
    Card(pad = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().then(if (worn.isNotEmpty()) Modifier.clickable(role = Role.Button) { open = !open } else Modifier).heightIn(min = 50.dp).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (all) 2.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!all) { Box(Modifier.width((30 + 18 * (minOf(worn.size, 3) - 1)).dp)) { worn.take(3).forEachIndexed { i, w -> WatchPic(w, 30.dp, Modifier.offset((18 * i).dp)) } }; GapW(12.dp) }
            Column(Modifier.weight(1f)) {
                T(tx("오늘 찬 시계"), if (all) Ui.t.label else Ui.t.tiny, Ui.c.muted)
                if (!all) T(worn.joinToString(", ") { it.name }, Ui.t.bodyB, max = 1)
            }
            GapW(10.dp)
            if (worn.isEmpty()) T(m.today.shortWeek, Ui.t.tiny, Ui.c.muted) else T(tx(if (open) "접기" else "바꾸기"), Ui.t.label, Ui.c.gold)
        }
        Reveal(all) {
            LazyRow(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
                items(m.watches, { it.id }) { w ->
                    val on = w in worn
                    Column(Modifier.width(if (bigText) 102.dp else 84.dp).clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Checkbox) { tap(); m.toggleWear(m.today, w); if (it) open = false }.padding(horizontal = 4.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box { WatchPic(w, 50.dp, Modifier.padding(3.dp)); if (on) Box(Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(Ui.c.ok).border(2.dp, Ui.c.surface, CircleShape), Alignment.Center) { Ic(Icon.Check, size = 12.dp, color = Ui.c.surface) } }
                        Gap(4.dp); Fit(w.name, Ui.t.tiny, if (on) Ui.c.ink else Ui.c.muted, align = TextAlign.Center, max = 2)
                    }
                }
            }
        }
    }
}

// ---- which watch is measured ----
@Composable
private fun Chooser(dial: Dp, wide: Boolean) {
    val m = LocalApp.current; val ws = m.watches
    if (ws.isEmpty()) { FirstWatch(dial); return }
    var list by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope(); val tap = rememberTap()
    val at = ws.indexOfFirst { it.id == m.watch?.id }.coerceAtLeast(0); val choose = tx("시계 고르기")
    val pager = rememberPagerState(at) { ws.size }
    LaunchedEffect(at, ws.size) { if (pager.currentPage != at && !pager.isScrollInProgress) pager.animateScrollToPage(at) }
    // only what happens from here on: coming back to this screen the pager starts where it was, while another watch may have been measured
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { p -> m.watches.getOrNull(p)?.let { if (it.id != m.watch?.id) { m.choose(it); tap() } } } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val page = dial + 26.dp
            HorizontalPager(pager, if (wide) Modifier.fadeSides() else Modifier, contentPadding = PaddingValues(horizontal = ((maxWidth - page) / 2).coerceAtLeast(0.dp)), pageSize = PageSize.Fixed(page), beyondViewportPageCount = 1, key = { ws.getOrNull(it)?.id ?: it }) { i ->
                val w = ws.getOrNull(i) ?: return@HorizontalPager
                Box(Modifier.fillMaxWidth().padding(vertical = 14.dp).graphicsLayer {
                    val to = ((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f); val d = abs(to); val s = 1f - 0.34f * d; scaleX = s; scaleY = s; alpha = 1f - 0.62f * d
                    translationX = to * 0.17f * dial.toPx()   // the neighbours shrink towards the chosen watch: enough of them shows to be recognised
                }, Alignment.Center) {
                    WatchPic(w, dial, Modifier.clip(CircleShape).semantics { contentDescription = w.name }.clickable(remember { MutableInteractionSource() }, null, onClickLabel = choose, role = Role.Button) { if (i == pager.currentPage) list = true else scope.launch { pager.animateScrollToPage(i) } }, crown = w.photo.isEmpty())
                }
            }
        }
        val w = m.watch ?: return
        Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { list = true }.padding(horizontal = 16.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) { T(w.name, Ui.t.name, align = TextAlign.Center, max = 2, modifier = Modifier.weight(1f, false)); GapW(6.dp); Ic(Icon.Down, choose, 17.dp, Ui.c.gold) }
            T(lastText(w), Ui.t.small, Ui.c.muted, align = TextAlign.Center)
        }
        Gap(12.dp)
    }
    if (list) WatchList(m.watch?.id, { list = false }, add = true) { m.choose(it) }
}

@Composable
private fun lastText(w: Watch): String {
    val m = LocalApp.current; val a = remember(m.store.log, w.id) { m.recs(w).lastOrNull() }
    return if (a == null) bphText(w.bph) + " · " + tx("아직 측정 기록이 없습니다.") else tx("지난 측정 {0} 초/일 · {1}", rateText(a.rate, 1), agoText(Day.of(a.ts), m.today))
}

/** list of the watches, to choose one */
@Composable
fun WatchList(now: String?, onClose: () -> Unit, add: Boolean = false, onPick: (Watch) -> Unit) {
    val m = LocalApp.current
    Sheet(tx("시계 고르기"), onClose) {
        for (w in m.watches) {
            val a = remember(m.store.log, w.id) { headline(m.recs(w)) }
            Choice(w.name, w.id == now, bphText(w.bph), { WatchPic(w, 44.dp) }, a?.let { rateText(it.rate, 1) }) { onPick(w); onClose() }
        }
        if (add) { Gap(8.dp); TextBtn(tx("새 시계 추가"), Modifier.padding(horizontal = 12.dp), icon = if (m.pro || m.store.watches.isEmpty()) Icon.Plus else Icon.Lock) { onClose(); m.addWatch() } }
    }
}

@Composable
private fun FirstWatch(dial: Dp) {
    val m = LocalApp.current
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Dial("ivory", dial * 0.86f, crown = true); Gap(16.dp)
        T(tx("내 시계를 등록해 주세요"), Ui.t.name, align = TextAlign.Center); Gap(4.dp)
        T(tx("모델을 고르면 진동수가 맞춰지고, 잴 때마다 기록이 시계별로 쌓입니다."), Ui.t.body, Ui.c.muted, Modifier.widthIn(max = 330.dp), TextAlign.Center); Gap(16.dp)
        Primary(tx("시계 등록하기"), icon = Icon.Plus) { m.addWatch() }; Gap(22.dp)
    }
}

// ---- how the watch lies ----
@Composable
private fun Positions() {
    val m = LocalApp.current
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) { T(tx("시계를 놓을 자세"), Ui.t.title, modifier = Modifier.weight(1f)) }
        PosGrid(m.pos) { m.choose(it) }
    }
}

/** the six positions as tiles; [done] marks positions already measured */
@Composable
fun PosGrid(now: Pos?, done: Set<Pos> = emptySet(), onPick: (Pos) -> Unit) {
    val tap = rememberTap()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in Pos.entries.chunked(3)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for (p in row) {
                val on = p == now; val bg by animateColorAsState(if (on) Ui.c.raised else Ui.c.surface.copy(alpha = 0.55f)); val bd by animateColorAsState(if (on) Ui.c.fill else Ui.c.line); val bw by animateDpAsState(if (on) 1.8.dp else 1.dp)
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.weight(1f).clip(shape).background(bg).border(bw, bd, shape).selectable(on, role = Role.RadioButton) { tap(); onPick(p) }) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        PosPic(p, 42.dp, if (on) Ui.c.ink else Ui.c.muted, Ui.c.gold); Gap(4.dp); Fit(p.small, Ui.t.tiny, if (on) Ui.c.ink else Ui.c.muted, align = TextAlign.Center, max = 2)
                    }
                    if (p in done) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(17.dp).clip(CircleShape).background(Ui.c.ok), Alignment.Center) { Ic(Icon.Check, tx("측정함"), 11.dp, Ui.c.surface) }
                }
            }
        }
    }
}

/** big screens have room for the last measurements of the chosen watch */
@Composable
private fun Recent() {
    val m = LocalApp.current; val w = m.watch ?: return; val l = m.log.filter { it.wid == w.id }.take(4); if (l.isEmpty()) return
    Heading(tx("최근 기록"), action = tx("모두 보기")) { m.showLog(w) }
    Card(pad = PaddingValues(0.dp)) { l.forEachIndexed { i, r -> if (i > 0) Line(Modifier.padding(start = 18.dp)); RecLine(r, null) } }
}

/** a measurement in one line; with large text the values stand below the name */
@Composable
fun RecLine(r: Rec, w: Watch?, onClick: (() -> Unit)? = null) {
    val m = LocalApp.current; val big = bigText; val values = listOfNotNull(r.amp?.let { ampText(it) }, r.be?.let { beatText(it) }).joinToString(" · ").ifEmpty { "—" }
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (w != null) { WatchPic(w, 38.dp); GapW(13.dp) } else { PosPic(Pos.of(r.pos) ?: Pos.UP, 30.dp, Ui.c.muted, Ui.c.gold); GapW(13.dp) }
        Column(Modifier.weight(1f)) {
            T(if (w != null) w.name else posText(r.pos), Ui.t.bodyB, max = if (big) 2 else 1)
            val ago = agoText(Day.of(r.ts), m.today); val today = Day.of(r.ts) == m.today
            T(if (w == null) ago + " · " + timeText(r.ts) else posText(r.pos) + " · " + if (today) timeText(r.ts) else ago, Ui.t.small, Ui.c.muted)
            if (big) T(values, Ui.t.small, Ui.c.muted)
            // why this one stays out of the averages and the statistics
            if (r.moved) T(tx("측정 중 움직임"), Ui.t.tiny, Ui.c.warn) else if ((r.snr ?: SNR_MIN) < SNR_MIN) T(tx("약한 신호"), Ui.t.tiny, Ui.c.warn)
        }
        GapW(10.dp)
        Column(horizontalAlignment = Alignment.End) {
            T(rateText(r.rate), Ui.t.num, max = 1)
            if (!big) T(values, Ui.t.tiny, Ui.c.muted, max = 1)
        }
    }
}

// ---- start ----
@Composable
private fun Start(onSettings: () -> Unit) {
    val m = LocalApp.current; val s = m.store.settings
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (m.watches.isEmpty()) Secondary(tx("등록하지 않고 재 보기"), Modifier.fillMaxWidth(), Icon.Mic) { m.measure() }
        else Primary(tx("측정 시작"), Modifier.fillMaxWidth(), Icon.Mic) { m.measure() }
        Row(Modifier.heightIn(min = 46.dp).clip(PILL).clickable(role = Role.Button, onClickLabel = tx("측정 설정"), onClick = onSettings).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(Icon.Tune, size = 16.dp, color = Ui.c.gold); GapW(7.dp)
            T(listOfNotNull(minutesText(s.seconds), bphText(m.watch?.bph), if (s.cal != 0.0) tx("보정 {0}", rateText(s.cal, 1)) else null).joinToString(" · "), Ui.t.label, Ui.c.muted)
        }
    }
}

@Composable
private fun MeasureSettings(onClose: () -> Unit) {
    val m = LocalApp.current; val s = m.store.settings; val w = m.watch
    Sheet(tx("측정 설정"), onClose) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            T(tx("측정 시간"), Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 6.dp))
            Segments(listOf(60 to minutesText(60), 120 to minutesText(120), 180 to minutesText(180)), s.seconds) { v -> m.set { it.copy(seconds = v) } }
            T(tx("길게 잴수록 값이 덜 흔들립니다."), Ui.t.small, Ui.c.muted, Modifier.padding(start = 4.dp, top = 6.dp)); Gap(18.dp)
            T(tx("약한 소리"), Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 6.dp))
            if (m.pro) {
                Segments(listOf(false to tx("약해도 계산"), true to tx("또렷할 때만")), s.clearOnly) { v -> m.set { it.copy(clearOnly = v) } }
                T(tx("케이스가 두꺼운 시계는 틱이 약합니다. 여러 틱을 겹쳐 계산합니다."), Ui.t.small, Ui.c.muted, Modifier.padding(start = 4.dp, top = 6.dp))
            } else ProLock(tx("케이스가 두꺼워 틱이 약한 시계도 잴 수 있습니다."), { onClose(); m.open(Page.Pro) })
            Gap(18.dp)
            T(tx("휴대폰 보정값"), Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 6.dp))
            Stepper(s.cal, 0.1, -60.0..60.0, { rateText(it, 1) + " " + tx("초/일") }) { v -> m.set { it.copy(cal = v) } }
            T(tx("휴대폰 녹음 회로의 시계도 하루 1~3초 정도 오차가 있습니다. 매장 타임그래퍼나 일주일 실측과 비교해 차이만큼 넣으면 앞으로 재는 모든 결과에 더해집니다."), Ui.t.small, Ui.c.muted, Modifier.padding(start = 4.dp, top = 6.dp)); Gap(14.dp)
        }
        Line(Modifier.padding(horizontal = 20.dp))
        if (w != null) ListRow(tx("시계의 진동수와 리프트 앵글"), bphText(w.bph) + " · " + degText(w.la), Icon.Watch, onClick = { onClose(); m.open(Page.Form(w.id)) })
        ListRow(tx("녹음 파일로 재기"), tx("휴대폰 녹음 앱으로 녹음한 m4a · mp3 · wav"), Icon.Wave, onClick = { onClose(); m.measureFile() })
    }
}
