package app.tgnote.timegrapher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.moneyText
import app.tgnote.timegrapher.core.monthTitle
import app.tgnote.timegrapher.core.shortWeek
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.core.weekLetters
import app.tgnote.timegrapher.core.weekStart
import app.tgnote.timegrapher.core.weekdayName
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.logic.WearStats
import app.tgnote.timegrapher.logic.idleOf

@Composable
fun WearTab(wide: Boolean) {
    val m = LocalApp.current; var open by remember { mutableStateOf<Day?>(null) }
    if (m.watches.isEmpty()) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Title(tx("착용")); Empty(tx("오늘 찬 시계를 기록해 보세요"), tx("시계를 등록하면 달력에 그날 찬 시계가 남고, 어떤 시계를 자주 차는지 보입니다."), tx("시계 등록하기")) { m.addWatch() } }; return }
    val stats = remember(m.watches, m.store.wear, m.today, m.store.settings.wearDays) { WearStats(m.watches, m.store.wear, m.today, m.store.settings.wearDays) }
    if (wide) Row(Modifier.fillMaxSize().padding(horizontal = SIDE), Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { Title(tx("착용"), side = 0.dp); Month { open = it }; Idle(); Gap(12.dp); WearNoteRow() }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 24.dp)) { Statistics(stats) }
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
        Title(tx("착용")); Column(Modifier.padding(horizontal = SIDE)) { Month { open = it }; Idle(); Gap(12.dp); WearNoteRow(); Gap(14.dp); Statistics(stats) }
    }
    open?.let { d -> DaySheet(d) { open = null } }
}

// ---- calendar ----
@Composable
private fun Month(onDay: (Day) -> Unit) {
    val m = LocalApp.current; val now = m.today.firstOfMonth; var month by remember { mutableStateOf(now) }
    val by = remember(m.wear, m.watches) { val ws = m.watches.associateBy { it.id }; m.wear.groupBy({ it.day }) { ws.getValue(it.wid) } }
    fun turn(k: Int) { val to = month.plusMonths(k); if (to <= now) month = to }; val go by rememberUpdatedState<(Int) -> Unit>(::turn)
    Card(Modifier.pointerInput(Unit) { var x = 0f; detectHorizontalDragGestures(onDragStart = { x = 0f }, onDragEnd = { if (x > 48.dp.toPx()) go(-1) else if (x < -48.dp.toPx()) go(1) }) { c, d -> c.consume(); x += d } }, pad = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icon.Back, tx("이전 달"), color = Ui.c.gold, size = 19.dp) { turn(-1) }
            T(month.monthTitle, Ui.t.title, modifier = Modifier.weight(1f), align = TextAlign.Center)
            if (month < now) IconBtn(Icon.Next, tx("다음 달"), color = Ui.c.gold, size = 19.dp) { turn(1) } else GapW(46.dp)
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) { for (i in 0..6) { val d = (i + weekStart) % 7; T(weekLetters[d], Ui.t.tiny, if (d == 0) Ui.c.bad.copy(alpha = 0.8f) else Ui.c.muted, Modifier.weight(1f), TextAlign.Center) } }
        AnimatedContent(month, transitionSpec = { val k = if (targetState > initialState) 1 else -1; (slideInHorizontally(tween(240)) { k * it / 3 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(240)) { -k * it / 3 } + fadeOut(tween(160))) using SizeTransform(clip = false) }) { mo ->
            val first = mo; val lead = Math.floorMod(first.weekday - weekStart, 7); val n = Day.daysIn(first.year, first.month)
            Column { for (r in 0 until (lead + n + 6) / 7) Row(Modifier.fillMaxWidth()) { for (i in 0..6) { val d = r * 7 + i - lead; Box(Modifier.weight(1f)) { if (d in 0 until n) DayCell(first + d, by[first + d] ?: emptyList(), onDay) } } } }
        }
        val list = by.filterKeys { it.firstOfMonth == month }; val top = list.values.flatten().groupingBy { it.id }.eachCount().entries.sortedByDescending { it.value }; val first = top.size == 1 || top.size > 1 && top[0].value > top[1].value   // a tie has no winner
        Line(Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        T(if (top.isEmpty()) tx("날짜를 누르면 그날 찬 시계를 기록할 수 있습니다.") else tx("이 달 착용 {0}일", list.size) + if (first) " · " + tx("가장 많이 찬 시계: {0} ({1}회)", m.watches.find { it.id == top[0].key }?.name ?: "", top[0].value) else "", Ui.t.small, Ui.c.muted, Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 6.dp), TextAlign.Center)
    }
}

@Composable
private fun DayCell(d: Day, worn: List<Watch>, onDay: (Day) -> Unit) {
    val today = LocalApp.current.today; val now = d == today; val label = d.shortWeek + (if (worn.isEmpty()) "" else ", " + worn.joinToString(", ") { it.name })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (d <= today) Modifier.clickable(role = Role.Button) { onDay(d) }.semantics { contentDescription = label } else Modifier).padding(vertical = 3.dp).heightIn(min = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.defaultMinSize(24.dp, 18.dp).clip(PILL).background(if (now) Ui.c.fill else Color.Transparent).padding(horizontal = 4.dp), Alignment.Center) { T("${d.day}", Ui.t.tiny, if (now) Ui.c.onFill else if (d > today) Ui.c.faint else Ui.c.muted, max = 1) }
        Gap(3.dp)
        when (worn.size) {
            0 -> if (d <= today) Box(Modifier.size(30.dp), Alignment.Center) { Box(Modifier.size(4.dp).clip(CircleShape).background(Ui.c.line)) }
            1 -> WatchPic(worn[0], 30.dp)
            else -> Box(Modifier.size(40.dp, 30.dp)) {
                WatchPic(worn[0], 25.dp, Modifier.align(Alignment.CenterStart)); WatchPic(worn[1], 25.dp, Modifier.align(Alignment.CenterEnd))
                if (worn.size > 2) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-2).dp).size(16.dp).clip(CircleShape).background(Ui.c.ink), Alignment.Center) { T("+${worn.size - 2}", Ui.t.tiny.fixed(9f), Ui.c.bg) }
            }
        }
    }
}

/** who was on the wrist that day */
@Composable
private fun DaySheet(d: Day, onClose: () -> Unit) {
    val m = LocalApp.current; val tap = rememberTap()
    Sheet(d.shortWeek, onClose) {
        T(tx("이날 찬 시계를 모두 고르세요."), Ui.t.small, Ui.c.muted, Modifier.padding(start = 22.dp, bottom = 6.dp))
        for (w in m.watches) CheckRow(w.name, m.wear.any { it.day == d && it.wid == w.id }, { WatchPic(w, 44.dp) }) { tap(); m.toggleWear(d, w) }
    }
}

@Composable
fun CheckRow(title: String, on: Boolean, lead: @Composable () -> Unit, onChange: () -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { onChange() }.padding(horizontal = 22.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        lead(); GapW(14.dp); T(title, if (on) Ui.t.bodyB else Ui.t.body, modifier = Modifier.weight(1f)); GapW(10.dp)
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) Ui.c.ok else Ui.c.tint), Alignment.Center) { if (on) Ic(Icon.Check, size = 15.dp, color = Ui.c.surface) }
    }

@Composable
private fun Idle() {
    val m = LocalApp.current; val l = remember(m.watches, m.store.wear, m.today) { m.watches.mapNotNull { idleOf(it, m.store.wear, m.today) }.filter { it.days >= 30 }.sortedByDescending { it.days } }; if (l.isEmpty()) return
    Gap(12.dp)
    Card(pad = PaddingValues(vertical = 14.dp)) {
        T(tx("30일 넘게 안 찬 시계"), Ui.t.title, modifier = Modifier.padding(horizontal = 18.dp)); Gap(4.dp)
        for (i in l.take(4)) Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { m.open(Page.OfWatch(i.watch.id)) }.padding(horizontal = 18.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { WatchPic(i.watch, 36.dp); GapW(12.dp); Column(Modifier.weight(1f)) { T(i.watch.name, Ui.t.label, max = if (bigText) 2 else 1); T(tx(if (i.never) "기록 후 {0}일째 안 참" else "{0}일째 안 참", i.days), Ui.t.small, Ui.c.muted) }; GapW(6.dp); Ic(Icon.Next, size = 16.dp, color = Ui.c.faint) }
    }
}

/** the question at lunchtime which watch is worn today */
@Composable
fun WearNoteRow(card: Boolean = true) {
    val m = LocalApp.current
    val row: @Composable () -> Unit = { SwitchRow(tx("점심(12~1시)에 오늘 찬 시계 묻기"), tx("알림에 붙은 시계 버튼을 누르면 앱을 열지 않아도 기록됩니다. 이미 기록한 날은 묻지 않습니다."), Icon.Bell, m.store.settings.wearNote) { m.wearNote(it) } }
    if (card) { if (m.store.settings.wearNote) Muted(); Card(pad = PaddingValues(0.dp)) { row() } } else row()
}

// ---- statistics ----
@Composable
private fun Statistics(s: WearStats) {
    val m = LocalApp.current; val w = m.store.settings.wearDays
    Heading(tx("착용 통계"))
    if (s.empty) { Card { T(tx("착용을 기록하면 순위와 요일별 경향이 여기에 모입니다."), Ui.t.small, Ui.c.muted) }; return }
    Card {
        Segments(listOf(30 to tx("30일"), 90 to tx("90일"), 365 to tx("1년"), 0 to tx("전체")), w) { v -> m.set { it.copy(wearDays = v) } }
        Gap(8.dp); val top = s.ranking.firstOrNull()?.second ?: 0
        if (top == 0) T(tx("이 기간에는 착용 기록이 없습니다."), Ui.t.small, Ui.c.muted, Modifier.padding(top = 6.dp))
        else for ((x, n) in s.ranking) if (n > 0) Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            WatchPic(x, 36.dp); GapW(12.dp)
            Column(Modifier.weight(1f)) { T(x.name, Ui.t.label, max = 1); Gap(6.dp); Meter(n.toFloat() / top, height = 7.dp) }
            GapW(12.dp); T(tx("{0}회", n), Ui.t.numS, modifier = Modifier.widthIn(min = 44.dp), align = TextAlign.End, max = 1)
        }
    }
    if (!m.pro) { Gap(12.dp); ProLock(tx("정리 후보, 요일별 경향, 월별 추이, 1회 착용당 비용까지 볼 수 있습니다."), { m.open(Page.Pro) }); return }
    Gap(12.dp)
    Card {
        T(tx("요일별로 가장 많이 찬 시계"), Ui.t.title); Gap(12.dp); val names = remember(m.today, app.tgnote.timegrapher.core.Lang.code) { (0..6).map { d -> (m.today + (d - m.today.weekday)).weekdayName } }
        Row(Modifier.fillMaxWidth()) { for (i in 0..6) { val d = (i + weekStart) % 7; val x = s.weekdays[d]; Column(Modifier.weight(1f).semantics(mergeDescendants = true) { x?.let { contentDescription = names[d] + " " + it.first.name } }, horizontalAlignment = Alignment.CenterHorizontally) { T(names[d], Ui.t.tiny, Ui.c.muted, max = 1); Gap(6.dp); if (x != null) WatchPic(x.first, 38.dp) else Box(Modifier.size(38.dp).clip(CircleShape).background(Ui.c.tint)); Gap(4.dp); T(if (x == null) "—" else tx("{0}회", x.second), Ui.t.tiny, max = 1) } } }
    }
    Gap(12.dp); Card { T(tx("월별 착용 기록 일수"), Ui.t.title); Gap(8.dp); Bars(s.months.map { "${it.first.month}" to it.second }, desc = tx("월별 착용 기록 일수")) }
    Gap(12.dp)
    Card {
        T(tx("정리 후보"), Ui.t.title)
        T(if (s.early) tx("기록이 한 달쯤 쌓이면 보여 드립니다.") else if (s.rarely.isEmpty()) tx("모든 시계를 고르게 차고 있습니다.") else tx("60일 넘게 안 찼거나 최근 1년 착용의 5%가 안 되는 시계입니다."), Ui.t.small, Ui.c.muted)
        for ((i, n) in s.rarely) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { WatchPic(i.watch, 36.dp); GapW(12.dp); Column(Modifier.weight(1f)) { T(i.watch.name, Ui.t.label, max = 1); T(tx(if (i.never) "기록 후 {0}일째 안 참" else "{0}일째 안 참", i.days) + " · " + tx("최근 1년 {0}회", n), Ui.t.small, Ui.c.muted) } }
    }
    Gap(12.dp)
    Card {
        T(tx("1회 착용당 비용"), Ui.t.title)
        T(if (s.cost.isEmpty()) tx("시계 편집에서 구매가를 넣으면 계산됩니다.") else tx("구매가 ÷ 지금까지 찬 횟수. 찰수록 내려갑니다."), Ui.t.small, Ui.c.muted)
        for ((x, c, n) in s.cost) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { WatchPic(x, 36.dp); GapW(12.dp); Column(Modifier.weight(1f)) { T(x.name, Ui.t.label, max = 1); T(if (n == 0) tx("아직 착용 기록 없음") else tx("{0}회", n), Ui.t.small, Ui.c.muted) }; GapW(8.dp); T(c?.let(::moneyText) ?: "—", Ui.t.numS, max = 1) }
    }
}
