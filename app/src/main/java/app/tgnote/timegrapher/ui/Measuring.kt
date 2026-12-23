package app.tgnote.timegrapher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.beatText
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.logic.countable
import app.tgnote.timegrapher.logic.healthOf
import app.tgnote.timegrapher.ui.Session.Phase
import kotlin.math.roundToInt

/** From the start button to the saved record: listening, measuring, the result and what to do with it. */
@Composable
fun MeasuringPage(wide: Boolean) {
    val m = LocalApp.current; val s = m.session ?: return
    var image by remember { mutableStateOf(false) }; val tap = rememberTap(true)
    LaunchedEffect(s, s.phase) { if (s.phase == Phase.RUN || s.phase == Phase.DONE) tap() }
    Column(Modifier.fillMaxSize()) {
        TopBar(s.watch?.name ?: tx("등록하지 않은 시계"), { m.leaveSession() }, close = true)
        AnimatedContent(s.phase, Modifier.weight(1f), transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, contentKey = { if (it < Phase.DONE) 0 else it.ordinal }) { p ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val flat = maxHeight < 440.dp && maxWidth >= 560.dp   // a phone lying on its side
                when {
                    p == Phase.FAILED -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Failed(s) }
                    p != Phase.DONE -> Running(s, p, flat)
                    // lying on its side: what to do with the result stands beside it, not below the edge of the screen
                    flat -> Halves({ Numbers(s, 220.dp); Verdict(s) }) { After(s) { image = true }; Gap(20.dp); Details(s) }
                    wide -> Halves({ Numbers(s, 300.dp); Verdict(s); Gap(18.dp); After(s) { image = true } }) { Details(s) }
                    else -> Column(Modifier.fillMaxSize().fadeBelow(20.dp).verticalScroll(rememberScrollState()).padding(horizontal = SIDE).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Numbers(s, 300.dp); Verdict(s); Gap(18.dp); After(s) { image = true }; Gap(20.dp); Details(s) }
                }
            }
        }
    }
    if (image) s.record()?.let { ReportSheet(it, s.watch) { image = false } }
}

/** two columns that scroll on their own */
@Composable
private fun Halves(a: @Composable ColumnScope.() -> Unit, b: @Composable ColumnScope.() -> Unit) = Row(Modifier.fillMaxSize().padding(horizontal = SIDE), Arrangement.spacedBy(28.dp)) {
    for (x in listOf(a, b)) Column(Modifier.weight(1f).fillMaxHeight().fadeBelow(20.dp).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, content = x)
}

// ---- while it runs ----
@Composable
private fun Running(s: Session, p: Phase, flat: Boolean) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val low = maxHeight < 640.dp; val gauge = if (maxHeight < 300.dp) 176.dp else if (low) 220.dp else 300.dp
    val state: @Composable ColumnScope.() -> Unit = {
        Progress(s, p)
        if (p != Phase.WORK) { Gap(if (low) 6.dp else 12.dp); Secondary(tx(if (p == Phase.LISTEN) "취소" else "멈추기"), small = true) { if (p == Phase.LISTEN) s.leave() else s.stop() } }
    }
    // the wheel gets the height that is left, or stays away
    val wheel: @Composable ColumnScope.() -> Unit = { BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) { val d = minOf(maxHeight, maxWidth, 236.dp); if (p != Phase.WORK && d >= 72.dp) BalanceWheel(s.beats, d) } }
    if (flat) Row(Modifier.fillMaxSize().padding(horizontal = SIDE), Arrangement.spacedBy(28.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { Numbers(s, gauge) }
        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, content = state); wheel() }
    } else Column(Modifier.fillMaxHeight().widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = SIDE), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { Numbers(s, gauge); Gap(if (low) 8.dp else 16.dp); state() }
        wheel()
    }
}

@Composable
private fun Progress(s: Session, p: Phase) {
    val wait = p == Phase.LISTEN; val pulse by rememberInfiniteTransition().animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    val part by animateFloatAsState(if (wait) 0f else if (p == Phase.WORK) 1f else s.sec / s.seconds, tween(140, easing = LinearEasing))
    Column(Modifier.fillMaxWidth().widthIn(max = 380.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Meter(part, height = 5.dp); Gap(9.dp)
        val live = s.live
        T(when {
            p == Phase.WORK -> tx("계산하는 중…")
            wait -> tx("시계 소리를 찾는 중…")
            else -> clock(s.sec) + " / " + clock(s.seconds.toFloat())
        }, if (p == Phase.RUN) Ui.t.numS else Ui.t.bodyB, modifier = Modifier.alpha(if (wait || p == Phase.WORK) pulse else 1f), align = TextAlign.Center)
        Gap(2.dp)
        T(when {
            p == Phase.WORK -> if (s.message.isNotEmpty()) s.message else ""
            wait -> tx("시계를 폰 아래쪽 마이크에 대 주세요.")
            s.reading == null -> if (live?.late == true) tx("소리가 약해 그대로 재고 있습니다.") else tx("시계 소리를 잡았습니다. {0}초부터 결과가 나옵니다.", s.first)
            else -> tx(if (s.reading!!.r.snr < 25) "약한 신호입니다. 시계를 마이크에 더 바짝 대 주세요." else "또렷한 신호입니다. 움직이지 말고 기다려 주세요.")
        }, Ui.t.small, Ui.c.muted, Modifier.heightIn(min = 19.dp).semantics { liveRegion = LiveRegionMode.Polite }, TextAlign.Center)
    }
}
private fun clock(s: Float) = "%d:%02d".format(java.util.Locale.US, s.toInt() / 60, s.toInt() % 60)

@Composable
private fun Failed(s: Session) = Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = SIDE), horizontalAlignment = Alignment.CenterHorizontally) {
    val m = LocalApp.current
    Gap(8.dp); Dial(s.watch?.dial ?: "ivory", 112.dp); Gap(22.dp); Banner(Tone.WARN, s.message); Gap(20.dp)
    if (!s.fromFile && !s.knocking) { Card { T(tx("이렇게 해 보세요"), Ui.t.title); Gap(12.dp); Tips(short = true) }; Gap(22.dp) }
    if (s.fromFile) Primary(tx("다른 파일 고르기"), Modifier.fillMaxWidth(), Icon.Wave) { m.measureFile() } else Primary(tx("다시 측정"), Modifier.fillMaxWidth(), Icon.Again, onClick = s.again)
    Gap(8.dp); Buttons { if (s.heard) TextBtn(tx("녹음 파일"), icon = Icon.Save) { m.saveWav(s) }; TextBtn(tx("닫기"), color = Ui.c.muted) { m.leaveSession() } }
}

// ---- the numbers ----
@Composable
private fun Numbers(s: Session, gauge: Dp) {
    val r = s.reading; val ok = r?.usable == true; var pick by remember { mutableStateOf(false) }
    val done = s.phase == Phase.DONE
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.clip(PILL).then(if (done) Modifier.clickable(role = Role.Button, onClickLabel = tx("자세 바꾸기")) { pick = true } else Modifier).heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PosPic(s.pos, 22.dp, Ui.c.muted, Ui.c.gold); GapW(8.dp); T(s.pos.text, Ui.t.label, Ui.c.muted); if (done) { GapW(6.dp); Ic(Icon.Down, size = 14.dp, color = Ui.c.gold) }
        }
        Gap(2.dp)
        Gauge(if (ok) r!!.rate else null, Modifier.width(gauge), faint = r?.rough == true); Gap(4.dp)
        Fit(if (ok) rateText(r!!.rate) else "—", if (gauge < 260.dp) Ui.t.big else Ui.t.huge, if (!ok || r!!.rough) Ui.c.faint else Ui.c.ink, align = TextAlign.Center)
        T(if (ok) tx("초/일") + "  ± " + fix(r!!.r.rateErr, if (r.r.rateErr < 10) 2 else 0) + if (r.rough) " · " + tx("예비값") else "" else tx("초/일"), Ui.t.label, Ui.c.muted, align = TextAlign.Center)
        Gap(if (gauge < 260.dp) 8.dp else 14.dp)
        Row(Modifier.fillMaxWidth().widthIn(max = 400.dp)) {
            Stat(tx("진폭"), if (ok) ampText(r!!.r.amp) else "—", Modifier.weight(1f)); Stat(tx("비트 에러"), if (ok) beatText(r!!.r.beatErr) else "—", Modifier.weight(1.2f)); Stat(tx("진동수"), if (ok) intText(r!!.r.bph) else "—", Modifier.weight(1f))
        }
    }
    if (pick) Sheet(tx("측정한 자세"), { pick = false }) { Column(Modifier.padding(horizontal = 18.dp)) { T(tx("잘못 골랐다면 여기서 바로잡을 수 있습니다."), Ui.t.small, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 12.dp)); PosGrid(s.pos) { s.correct(it); pick = false } } }
}

// ---- the result: what it says, keep it, and go on ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Verdict(s: Session) {
    val r = s.reading ?: return
    Gap(14.dp); T(rateSentence(r.rate), Ui.t.title, align = TextAlign.Center)
    if (s.message.isNotEmpty()) T(s.message, Ui.t.small, Ui.c.warn, align = TextAlign.Center)
    if (!r.rough) { Gap(10.dp); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) { Norm("COSC −4~+6", r.rate in -4.0..6.0); Norm("METAS 0~+5", r.rate in 0.0..5.0) } }
    if (r.r.moved) { Gap(12.dp); Banner(Tone.WARN, tx("측정 도중 시계가 움직인 것 같습니다. 한 자세로 고정하고 다시 재 주세요.")) }
}

@Composable
private fun After(s: Session, onImage: () -> Unit) {
    val m = LocalApp.current; if (s.reading == null) return; val saved = s.saved
    if (saved == null) Primary(tx("기록에 저장"), Modifier.fillMaxWidth(), Icon.Save) { s.save() }
    else {
        val w = s.watch; val h = remember(m.store.log, saved) { w?.let { m.recs(it) }?.let { l -> if (l.lastOrNull { it.ts == saved }?.let(::countable) == true) healthOf(l) else null } }
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), Arrangement.Center, Alignment.CenterVertically) { Ic(Icon.Check, size = 21.dp, color = Ui.c.ok); GapW(8.dp); T(tx("기록에 저장했습니다."), Ui.t.bodyB, Ui.c.ok) }
        if (h != null) { Gap(4.dp); Banner(h.tone, h.title, h.text) }
    }
    Gap(12.dp)
    Row(Modifier.fillMaxWidth()) {
        Tool(Icon.Again, tx("다시 측정"), onClick = if (s.fromFile) ({ m.measureFile() }) else s.again); Tool(Icon.Image, tx("결과 이미지"), onClick = onImage)
        if (!s.fromFile) Tool(Icon.Wave, tx("녹음 파일")) { m.saveWav(s) }
    }
    if (saved != null && s.watch != null && !s.fromFile) {
        val w = s.watch; val done = m.recs(w).filter { Day.of(it.ts) == m.today }.mapNotNull { Pos.of(it.pos) }.toSet()
        Gap(18.dp); Card {
            T(if (done.size == Pos.entries.size) tx("여섯 자세를 모두 쟀습니다") else tx("이어서 다른 자세 재기"), Ui.t.title); T(tx("시계를 새 자세로 놓고 누르면 바로 시작합니다."), Ui.t.small, Ui.c.muted); Gap(12.dp)
            PosGrid(null, done) { m.measure(w, it) }
        }
    }
}
@Composable private fun Norm(s: String, inside: Boolean) = Tag(s + " " + tx(if (inside) "이내" else "벗어남"), if (inside) Tone.OK else Tone.NOTE)

@Composable
private fun Details(s: Session) {
    val r = s.reading ?: return
    val notes = remember(r, s.phase) { r.notes() }
    if (notes.isNotEmpty()) { Card { notes.forEachIndexed { i, (t, x) -> if (i > 0) Gap(10.dp); Row { Ic(if (t == Tone.NOTE) Icon.Info else Icon.Alert, size = 18.dp, color = t.ink(), modifier = Modifier.padding(top = 1.dp)); GapW(10.dp); T(x, Ui.t.small, modifier = Modifier.weight(1f)) } } }; Gap(12.dp) }
    Card { T(tx("트레이스"), Ui.t.title); T(tx("점이 곧게 이어지면 고르게 가고, 두 줄이 벌어지면 비트 에러가 있습니다."), Ui.t.small, Ui.c.muted); Gap(12.dp); Trace(r.r) }
    Gap(12.dp)
    Card {
        T(tx("평균 틱 파형"), Ui.t.title); T(r.r.liftMs?.let { tx("언락에서 드롭까지 {0} ms · 이 시간으로 진폭을 계산합니다.", fix(it, 2)) } ?: tx("언락과 드롭 소리를 구분하지 못했습니다."), Ui.t.small, Ui.c.muted); Gap(10.dp); TickShape(r.r); Gap(14.dp); Line(); Gap(12.dp)
        Row(Modifier.fillMaxWidth()) { Stat(tx("신호 대 잡음비"), r.r.snr.roundToInt().toString(), Modifier.weight(1f), Ui.t.numS); Stat(tx("측정 시간"), tx("{0}초", r.r.dur.roundToInt()), Modifier.weight(1f), Ui.t.numS); Stat(tx("리프트 앵글"), degText(r.r.la), Modifier.weight(1f), Ui.t.numS) }
    }
    Gap(12.dp); T(tx("±는 이번 측정의 계산 오차입니다. 자세나 태엽 상태가 바뀌면 시계의 실제 오차는 하루 몇 초씩 달라집니다. 진폭은 휴대폰 마이크 특성상 ±20° 정도의 참고값입니다."), Ui.t.small, Ui.c.muted, Modifier.padding(horizontal = 4.dp))
}
