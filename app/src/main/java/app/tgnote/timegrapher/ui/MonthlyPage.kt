package app.tgnote.timegrapher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.monthTitle
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.logic.Monthly
import kotlin.math.abs
import kotlin.math.roundToInt

/** the way in, on top of the records */
@Composable
fun MonthlyRow(modifier: Modifier = Modifier) {
    val m = LocalApp.current
    Card(modifier, pad = PaddingValues(0.dp)) { ListRow(tx("월간 리포트"), tx("오차와 진폭의 변화, 많이 찬 시계, 챙길 시계를 한눈에 봅니다."), Icon.Chart, value = if (m.pro) null else tx("프로"), onClick = { m.open(if (m.pro) Page.Month else Page.Pro) }) }
}

/** a month at a glance (pro) */
@Composable
fun MonthlyPage() {
    val m = LocalApp.current; val range = remember(m.log, m.wear, m.today) { Monthly.range(m.log, m.wear, m.today) }
    Column(Modifier.fillMaxSize()) {
        TopBar(tx("월간 리포트"), { m.back() })
        if (range == null) { Scroll { Empty(tx("아직 저장한 측정이 없습니다"), tx("측정과 착용을 기록하면 달마다 한 장으로 모아 보여 드립니다.")) }; return@Column }
        var month by remember { mutableStateOf(Monthly.start(range, m.today)) }; val r = remember(month, m.watches, m.log, m.wear, m.today) { Monthly(month, m.watches, m.log, m.wear, m.today) }
        Scroll {
            Column(Modifier.padding(horizontal = SIDE)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (month > range.start) IconBtn(Icon.Back, tx("이전 달"), color = Ui.c.gold, size = 19.dp) { month = month.plusMonths(-1) } else GapW(46.dp)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T(month.monthTitle, Ui.t.name, align = TextAlign.Center); if (r.running) T(tx("오늘까지의 기록입니다."), Ui.t.small, Ui.c.muted, align = TextAlign.Center) }
                    if (month < range.endInclusive) IconBtn(Icon.Next, tx("다음 달"), color = Ui.c.gold, size = 19.dp) { month = month.plusMonths(1) } else GapW(46.dp)
                }
                Gap(12.dp)
                Card { Row(Modifier.fillMaxWidth()) { Stat(tx("측정"), tx("{0}회", r.measured), Modifier.weight(1f)); Stat(tx("잰 시계"), tx("{0}개", r.watchesMeasured), Modifier.weight(1f)); Stat(tx("착용"), tx("{0}일", r.days), Modifier.weight(1f)) } }
                Heading(tx("시계별 변화"), Modifier.padding(top = 8.dp)); Changes(r)
                Heading(tx("챙길 시계"), Modifier.padding(top = 8.dp)); Care(r)
                if (r.ranking.isNotEmpty()) { Heading(tx("많이 찬 시계"), Modifier.padding(top = 8.dp)); Worn(r) }
            }
        }
    }
}

@Composable
private fun Changes(r: Monthly) {
    val m = LocalApp.current
    if (r.lines.isEmpty()) { Card { T(tx(if (r.measured == 0) "이 달에 저장한 측정이 없습니다." else "비교할 만큼 또렷한 측정이 없습니다."), Ui.t.small, Ui.c.muted) }; return }
    Card(pad = PaddingValues(0.dp)) {
        r.lines.forEachIndexed { i, l ->
            if (i > 0) Line(Modifier.padding(start = 18.dp))
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { m.open(Page.OfWatch(l.watch.id)) }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                WatchPic(l.watch, 40.dp); GapW(12.dp)
                Column(Modifier.weight(1f)) {
                    T(l.watch.name, Ui.t.label, max = 2); T(posText(l.now.pos) + " · " + tx("{0}회", l.now.total), Ui.t.small, Ui.c.muted)
                    val a = l.amp?.roundToInt()
                    T(l.rate.let { d -> if (d == null) tx("비교할 이전 기록이 없습니다.") else if (abs(d) < 0.05) tx("평소와 같음") else tx("평소보다 {0}초", rateText(d, 1)) } + if (a == null) "" else " · " + tx("진폭 {0}°", if (a > 0) "+$a" else if (a < 0) "−${-a}" else "±0"), Ui.t.small)
                }
                GapW(10.dp); Column(horizontalAlignment = Alignment.End) { T(rateText(l.now.rate, 1), Ui.t.num, max = 1); T(tx("초/일"), Ui.t.tiny, Ui.c.muted, max = 1); if (l.now.amp != null) T(ampText(l.now.amp), Ui.t.small, Ui.c.muted, max = 1) }
            }
        }
    }
    T(tx("'평소'는 그 달이 되기 전, 같은 자세로 잰 최근 5회의 평균입니다. 움직였거나 소리가 약한 기록은 뺍니다."), Ui.t.small, Ui.c.muted, Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
}

/** what is worth a look: unlike itself, an overhaul coming up, not measured */
@Composable
private fun Care(r: Monthly) {
    val m = LocalApp.current
    val l: List<Triple<Watch, String, Tone?>> = r.health.map { (w, h) -> Triple(w, h.title, h.tone) } + r.service.map { (w, s) -> Triple(w, s.text, s.tone) } + r.missed.map { Triple(it, tx("이 달에 재지 않았습니다."), null) }
    if (l.isEmpty()) { Card { T(tx(if (r.measured == 0) "이 달에 저장한 측정이 없습니다." else "따로 챙길 시계가 없습니다."), Ui.t.small, Ui.c.muted) }; return }
    Card(pad = PaddingValues(0.dp)) {
        l.forEachIndexed { i, (w, s, t) ->
            if (i > 0) Line(Modifier.padding(start = 18.dp))
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { m.open(Page.OfWatch(w.id)) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                WatchPic(w, 36.dp); GapW(12.dp); Column(Modifier.weight(1f)) { T(w.name, Ui.t.label, max = 2); T(s, Ui.t.small, t?.ink() ?: Ui.c.muted) }; GapW(6.dp); Ic(Icon.Next, size = 16.dp, color = Ui.c.faint)
            }
        }
    }
}

@Composable
private fun Worn(r: Monthly) = Card {
    val top = r.ranking[0].second
    for ((w, n) in r.ranking.take(5)) Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        WatchPic(w, 36.dp); GapW(12.dp); Column(Modifier.weight(1f)) { T(w.name, Ui.t.label, max = 1); Gap(6.dp); Meter(n.toFloat() / top, height = 7.dp) }
        GapW(12.dp); T(tx("{0}회", n), Ui.t.numS, modifier = Modifier.widthIn(min = 44.dp), align = TextAlign.End, max = 1)
    }
}
