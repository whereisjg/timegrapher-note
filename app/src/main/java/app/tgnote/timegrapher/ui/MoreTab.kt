package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.core.ampText
import app.tgnote.timegrapher.core.beatText
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.full
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.Backup
import app.tgnote.timegrapher.data.Settings
import app.tgnote.timegrapher.logic.BoardRow
import kotlinx.coroutines.launch

@Composable
fun MoreTab() {
    val m = LocalApp.current; val s = m.store.settings
    var lang by remember { mutableStateOf(false) }; var weeks by remember { mutableStateOf(false) }; var wipe by remember { mutableStateOf(false) }; var load by remember { mutableStateOf<Backup?>(null) }
    Scroll {
        Title(tx("더보기"))
        Column(Modifier.padding(horizontal = SIDE)) {
            if (m.moving != null) { NotMoved(); Gap(12.dp) }
            ProCard(); Gap(6.dp)
            Heading(tx("알림")); Muted()
            Rows(Modifier,
                { ListRow(tx("측정 시기에 알림 받기"), tx("잰 지 오래된 시계를 일요일 오전 10시에 한 번에 모아 알려 드립니다."), Icon.Bell, value = weeksText(s.measureWeeks), onClick = { weeks = true }) },
                { SwitchRow(tx("오버홀 시기에 알림 받기"), tx("날짜를 넣은 시계는 권장 시기 6개월 전과 그날 오전 10시에 알려 드립니다."), Icon.Bell, s.remind) { m.remind(it) } },
                { WearNoteRow(card = false) },
                if (s.remind || s.wearNote || s.measureWeeks > 0) ({ ListRow(tx("시험 알림 보내기"), icon = Icon.Info, onClick = { m.testAlarm() }) }) else null)
            Heading(tx("익명 통계"), Modifier.padding(top = 8.dp))
            Rows(Modifier, { ListRow(tx("같은 시계들과 비교하기"), tx("같은 모델·무브먼트를 쓰는 사람들의 진폭과 비트 에러"), Icon.People, value = tx(if (s.share) "켜짐" else "꺼짐"), onClick = { m.open(Page.Stats) }) })
            Heading(tx("백업"), Modifier.padding(top = 8.dp))
            Rows(Modifier,
                { ListRow(tx("백업 파일 저장"), tx("시계 {0}개 · 기록 {1}개", m.store.watches.size, m.store.log.size), Icon.Save, onClick = { m.saveBackup() }) },
                { ListRow(tx("백업 불러오기"), icon = Icon.Backup, onClick = { m.host.pickText { t -> val b = t?.let(Backup::read); if (b == null) m.say(tx("워치노트 백업 파일이 아닙니다.")) else load = b } }) })
            T(tx("시계와 측정 기록은 이 폰 안에만 있습니다. 폰을 바꾸거나 앱을 지우기 전에 백업 파일을 저장해 두세요."), Ui.t.small, Ui.c.muted, Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
            Heading(tx("앱"))
            Rows(Modifier,
                { ListRow(tx("언어"), icon = Icon.Globe, value = Lang.all.first { it.first == Lang.code }.second, onClick = { lang = true }) },
                { ListRow(tx("잘 재는 법"), icon = Icon.Help, onClick = { m.open(Page.Help) }) },
                { ListRow(tx("앱 정보"), icon = Icon.Info, value = m.host.version, onClick = { m.open(Page.About) }) })
            if (m.store.log.isNotEmpty()) TextBtn(tx("측정 기록 모두 지우기"), Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp), Ui.c.bad) { wipe = true }
        }
    }
    if (lang) Sheet(tx("언어"), { lang = false }) { for ((c, n) in Lang.all) Choice(n, Lang.code == c) { m.language(c); lang = false } }
    if (weeks) Sheet(tx("측정 시기에 알림 받기"), { weeks = false }) {
        for (n in Settings.WEEKS) Choice(weeksText(n), s.measureWeeks == n) { weeks = false; m.measureNote(n) }
        T(tx("한 번이라도 잰 시계만 알려 드립니다. 세 번 알려도 재지 않은 시계는 다시 잴 때까지 알리지 않습니다."), Ui.t.small, Ui.c.muted, Modifier.padding(horizontal = 22.dp, vertical = 10.dp))
    }
    if (wipe) Ask(tx("측정 기록 {0}개를 모두 지울까요?", m.store.log.size), tx("되돌릴 수 없습니다. 시계와 착용 기록은 남습니다."), tx("모두 지우기"), true, { wipe = false }) { wipe = false; m.store.clearLog(); m.say(tx("측정 기록을 모두 지웠습니다.")) }
    load?.let { b -> Ask(tx("이 백업으로 바꿀까요?"), (b.at?.let { tx("{0}에 만든 백업입니다.", Day.of(it).full) + " " } ?: "") + tx("시계 {0}개와 기록 {1}개가 들어 있습니다. 지금 이 폰의 시계 {2}개와 기록 {3}개는 이 내용으로 바뀝니다.", b.watches.size, b.log.size, m.store.watches.size, m.store.log.size), tx("이 백업으로 바꾸기"), true, { load = null }) { load = null; m.load(b); m.say(tx("백업을 불러왔습니다: 시계 {0}개, 기록 {1}개.", b.watches.size, b.log.size)) } }
}

private fun weeksText(n: Int) = if (n == 0) tx("꺼짐") else tx("{0}주마다", n)

/** the column of a page: scrolls, and stays readable on wide screens */
@Composable
fun Scroll(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 30.dp), content = content) }

/** an alarm is on, but the phone holds back this app's notifications */
@Composable
fun Muted() { val m = LocalApp.current; if (m.muted) { Banner(Tone.WARN, tx("알림이 꺼져 있습니다."), action = tx("설정 열기")) { m.host.openSettings(true) }; Gap(10.dp) } }

@Composable
private fun ProCard() {
    val m = LocalApp.current
    if (m.pro) { Rows(Modifier, { ListRow(tx("워치노트 프로"), tx("모든 기능을 쓰고 있습니다."), Icon.Crown, value = if (m.shop.subscribed) tx("구독 관리") else null, onClick = if (m.shop.subscribed) ({ m.host.manage() }) else ({ m.open(Page.Pro) })) }); return }
    Column(Modifier.fillMaxWidth().clip(CARD).background(Brush.linearGradient(listOf(Ui.c.tint, Ui.c.surface))).border(1.dp, Ui.c.brass.copy(alpha = 0.55f), CARD).clickable(role = Role.Button) { m.open(Page.Pro) }.padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Ic(Icon.Crown, size = 24.dp, color = Ui.c.gold); GapW(10.dp); T(tx("워치노트 프로"), Ui.t.name, modifier = Modifier.weight(1f)); if (m.shop.trial > 0) Tag(tx("{0}일 무료", m.shop.trial), Tone.NOTE, Modifier.background(Ui.c.raised, PILL)) }
        Gap(8.dp); T(tx("시계를 모두 등록하고, 월간 리포트와 자세별 차이, 착용 통계까지 봅니다."), Ui.t.body, Ui.c.muted); Gap(14.dp)
        Primary(tx("프로 알아보기"), Modifier.fillMaxWidth()) { m.open(Page.Pro) }
    }
}

// ---- anonymous statistics ----
private class Board(val rows: List<BoardRow>?)
@Composable
fun StatsPage() {
    val m = LocalApp.current; val on = m.share.on; var what by remember { mutableStateOf(false) }; var flat by remember { mutableStateOf(true) }; var ask by remember { mutableStateOf(false) }; var again by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TopBar(tx("같은 시계들과 비교하기"), { m.back() })
        Scroll {
            Column(Modifier.padding(horizontal = SIDE)) {
                T(tx("같은 시계를 쓰는 사람들의 측정값을 이름 없이 모아, 내 시계의 진폭과 비트 에러가 어디쯤인지 보여 드립니다."), Ui.t.body, Ui.c.muted, Modifier.padding(horizontal = 4.dp)); Gap(14.dp)
                Rows(Modifier,
                    { SwitchRow(tx("익명으로 측정값을 공유하고 통계 보기"), tx("꺼 두면 서버와 통신하지 않습니다."), Icon.People, on) { v -> val n = m.share.switch(v); m.say(if (!v) tx("공유를 껐습니다. 이제 서버와 통신하지 않습니다.") else if (n > 0) tx("공유를 켰습니다. 저장해 둔 최근 기록 {0}개와 앞으로 저장하는 측정을 익명으로 보냅니다.", n) else tx("공유를 켰습니다. 앞으로 저장하는 측정을 익명으로 보냅니다.")) } },
                    { ListRow(tx("보내는 정보"), icon = Icon.Info, onClick = { what = true }) },
                    if (m.share.known) ({ ListRow(tx("내가 올린 값 모두 지우기"), icon = Icon.Trash, onClick = { ask = true }) }) else null)
                if (!on) return@Column
                Gap(8.dp); Heading(tx("모델·무브먼트별 가운데 값"))
                val b by produceState<Board?>(null, on, again) { value = null; value = try { Board(m.share.board()) } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; Board(null) } }
                val rows = b?.rows
                when {
                    b == null -> Card { T(tx("통계를 불러오는 중…"), Ui.t.small, Ui.c.muted) }
                    rows == null -> Card { T(tx("통신하지 못했습니다. 잠시 후 다시 시도해 주세요."), Ui.t.small, Ui.c.muted); Gap(12.dp); Secondary(tx("다시 시도"), icon = Icon.Again, small = true) { again++ } }
                    rows.isEmpty() -> Card { T(tx("아직 통계가 쌓이지 않았습니다. 같은 무브먼트를 쓰는 기기가 5대 이상 모이면 여기에 나옵니다."), Ui.t.small, Ui.c.muted) }
                    else -> {
                        Segments(listOf(true to tx("눕힌 자세"), false to tx("세운 자세")), flat) { flat = it }; Gap(10.dp)
                        val l = rows.filter { it.flat == flat }
                        if (l.isEmpty()) Card { T(tx("이 자세의 통계는 아직 없습니다."), Ui.t.small, Ui.c.muted) }
                        else Card(pad = PaddingValues(0.dp)) { l.forEachIndexed { i, r -> if (i > 0) Line(Modifier.padding(start = 18.dp)); Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(r.label, Ui.t.bodyB); T(tx("{0}명", intText(r.n)), Ui.t.small, Ui.c.muted) }; GapW(10.dp); Column(horizontalAlignment = Alignment.End) { T(ampText(r.amp), Ui.t.num, max = 1); T(beatText(r.be), Ui.t.tiny, Ui.c.muted, max = 1) } } } }
                    }
                }
            }
        }
    }
    if (what) Sheet(tx("보내는 정보"), { what = false }) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            T(tx("보냅니다"), Ui.t.label, Ui.c.gold); for (s in listOf(tx("시계 모델(목록에서 고른 모델이나 직접 입력한 모델 이름)과 무브먼트"), tx("진동수, 자세(눕힘/세움), 오차, 진폭, 비트 에러"), tx("이 폰에 임의로 붙인 번호"))) Bullet(s, true); Gap(14.dp)
            T(tx("보내지 않습니다"), Ui.t.label, Ui.c.gold); for (s in listOf(tx("시계에 붙인 이름, 사진, 메모, 날짜, 가격"), tx("녹음한 소리, 착용 기록"), tx("계정, 이름, 연락처, 위치"))) Bullet(s, false); Gap(14.dp)
            T(tx("신호가 또렷한 측정(신호 대 잡음비 50 이상)만 보내고, 5명이 모인 모델부터 통계에 나옵니다."), Ui.t.small, Ui.c.muted)
        }
    }
    if (ask) Ask(tx("올린 값을 모두 지울까요?"), tx("이 폰이 서버에 올린 측정값을 지웁니다. 폰에 있는 기록은 그대로입니다."), tx("지우기"), true, { ask = false }) { ask = false; m.scope.launch { val n = m.share.forget(); m.say(if (n == null) tx("통신하지 못했습니다. 잠시 후 다시 시도해 주세요.") else tx("서버에 올린 값 {0}개를 지웠습니다.", n)); again++ } }
}
@Composable private fun Bullet(s: String, yes: Boolean) = Row(Modifier.padding(top = 7.dp)) { Ic(if (yes) Icon.Check else Icon.Close, size = 17.dp, color = if (yes) Ui.c.ok else Ui.c.faint, modifier = Modifier.padding(top = 2.dp)); GapW(10.dp); T(s, modifier = Modifier.weight(1f)) }

// ---- how to measure ----
@Composable
fun HelpPage() {
    val m = LocalApp.current
    Column(Modifier.fillMaxSize()) {
        TopBar(tx("잘 재는 법"), { m.back() })
        Scroll {
            Column(Modifier.padding(horizontal = SIDE)) {
                Card { HowPic(); Gap(16.dp); Tips() }; Gap(12.dp)
                Card { T(tx("한 번의 값보다 변화를 보세요"), Ui.t.title); Gap(6.dp); T(tx("집에서 쓰는 혈압계처럼, 같은 폰으로 같은 자세를 자주 재면 평소 값이 만들어집니다. 폰마다 조금씩 있는 오차는 늘 같은 만큼이라 변화를 보는 데는 문제가 없습니다. 평소와 달라지면 앱이 알려 드립니다."), Ui.t.body, Ui.c.muted) }
                Heading(tx("결과 읽기"), Modifier.padding(top = 8.dp))
                Card {
                    val l = listOf(tx("오차 (초/일)") to tx("하루에 몇 초 빨라지거나(+) 느려지는지(−)입니다. ±는 이번 측정의 계산 오차입니다."),
                        tx("진폭 (°)") to tx("밸런스 휠이 한 번에 도는 각도입니다. 태엽이 충분하면 눕힌 자세에서 270~310°가 흔하고, 세우면 더 낮습니다. 휴대폰으로는 ±20° 정도의 참고값입니다."),
                        tx("비트 에러 (ms)") to tx("'틱'과 '톡' 사이 간격이 얼마나 다른지입니다. 0에 가까울수록 고릅니다."),
                        tx("진동수 (bph)") to tx("한 시간에 똑딱이는 횟수입니다. 28,800이면 1초에 8번입니다."),
                        tx("리프트 앵글 (°)") to tx("진폭을 계산할 때 쓰는 무브먼트의 고유 값입니다. 모르면 52°로 두세요. 오차와 비트 에러에는 영향이 없습니다."),
                        "COSC · METAS" to tx("크로노미터 인증의 하루 오차 범위입니다. COSC는 −4~+6초, METAS는 0~+5초이고, 여기서는 비교용 참고 표시입니다."))
                    l.forEachIndexed { i, (a, b) -> if (i > 0) Line(Modifier.padding(vertical = 13.dp)); T(a, Ui.t.bodyB); Gap(3.dp); T(b, Ui.t.small, Ui.c.muted) }
                }
            }
        }
    }
}

@Composable
fun Tips(short: Boolean = false) {
    val l = listOf(tx("조용한 곳에서") to tx("선풍기, 키보드, TV 소리를 피하세요."),
        tx("시계를 마이크에 바로") to tx("폰 아래쪽 마이크 구멍에 시계 옆면이나 뒷면을 붙입니다."),
        tx("부드러운 곳 위에") to tx("수건이나 책 위에 두면 책상 울림이 줄어듭니다."),
        tx("태엽은 충분히") to tx("태엽이 풀려 있으면 진폭이 낮게 나옵니다."),
        tx("끝날 때까지 그대로") to tx("재는 동안 시계와 폰을 움직이지 마세요."))
    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        l.take(if (short) 3 else 5).forEachIndexed { i, (a, b) -> Row { Box(Modifier.size(28.dp).clip(CircleShape).background(Ui.c.tint), Alignment.Center) { T("${i + 1}", Ui.t.numXs.fixed(), Ui.c.gold) }; GapW(13.dp); Column(Modifier.weight(1f).padding(top = 2.dp)) { T(a, Ui.t.bodyB); T(b, Ui.t.small, Ui.c.muted) } } }
    }
}

/** the lower end of the phone, where its microphone is, with a watch held against it */
@Composable
fun HowPic(modifier: Modifier = Modifier) {
    val c = Ui.c
    Box(modifier.fillMaxWidth(), Alignment.TopCenter) {
        Box(Modifier.size(200.dp, 226.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val u = size.width / 200f; val r = 22 * u
                fun o(x: Float, y: Float) = Offset(x * u, y * u)
                for ((x, w) in listOf(82f to 5f, 118f to 5f)) for ((a, b) in listOf(134f to 146f, 212f to 226f)) drawLine(c.faint, o(x, a), o(x, b), w * u)
                clipRect(bottom = 131 * u) {
                    drawRoundRect(c.raised, o(31f, -60f), Size(138 * u, 186 * u), CornerRadius(r)); drawRoundRect(c.ink, o(31f, -60f), Size(138 * u, 186 * u), CornerRadius(r), style = Stroke(3f * u))
                    drawRoundRect(c.line, o(38f, -60f), Size(124 * u, 179 * u), CornerRadius(16 * u), style = Stroke(1f * u))
                    // the measurement on its screen
                    drawArc(c.brass, 180f, 180f, false, o(64f, 28f), Size(72 * u, 72 * u), style = Stroke(3.4f * u))
                    for (i in 0..10) rotate(-90f + i * 18f, o(100f, 64f)) { drawLine(c.muted, o(100f, 33f), o(100f, if (i % 5 == 0) 40f else 37f), 1.2f * u) }
                    rotate(18f, o(100f, 64f)) { drawLine(c.ink, o(100f, 68f), o(100f, 37f), 2f * u, StrokeCap.Round) }; drawCircle(c.brassEdge, 3.6f * u, o(100f, 64f))
                    drawRoundRect(c.ink.copy(alpha = 0.75f), o(82f, 78f), Size(36 * u, 8 * u), CornerRadius(4 * u)); for (x in listOf(56f, 88f, 120f)) drawRoundRect(c.line, o(x, 97f), Size(24 * u, 5 * u), CornerRadius(3 * u))
                    drawRect(Brush.verticalGradient(listOf(c.surface, c.surface.copy(alpha = 0f)), 0f, 26 * u), size = Size(size.width, 26 * u))
                }
                drawLine(c.fill, o(94f, 126f), o(106f, 126f), 4f * u, StrokeCap.Round)
                // the ticking on its way to the microphone
                for (i in 0..2) for (k in listOf(-1, 1)) drawArc(c.gold.copy(alpha = 0.9f - i * 0.26f), if (k < 0) 150f else -30f, 60f, false, o(100f - 52 - i * 9f, 179f - 52 - i * 9f), Size((104 + i * 18) * u, (104 + i * 18) * u), style = Stroke(1.8f * u, cap = StrokeCap.Round))
            }
            Dial("ivory", 88.dp, Modifier.align(Alignment.BottomCenter).offset(y = (-3).dp))
        }
    }
}

// ---- about ----
@Composable
fun AboutPage() {
    val m = LocalApp.current; var font by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(tx("앱 정보"), { m.back() })
        Scroll {
            Column(Modifier.fillMaxWidth().padding(horizontal = SIDE), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(12.dp); Dial("black", 118.dp, crown = true); Gap(16.dp); T(tx("워치노트"), Ui.t.screen); T(tx("버전 {0}", m.host.version), Ui.t.small, Ui.c.muted); Gap(22.dp)
                Rows(Modifier, { ListRow(tx("개인정보처리방침"), icon = Icon.Lock, onClick = { m.host.open(PRIVACY) }) }, { ListRow(tx("글꼴 라이선스"), "Noto Serif KR · SIL Open Font License 1.1", Icon.Text, onClick = { font = true }) })
                Gap(14.dp); T(tx("측정값은 휴대폰 마이크로 얻은 참고값입니다. 보증 수리나 규격 검사에는 매장의 전용 장비로 잰 값을 쓰세요. 앱에 나오는 브랜드와 모델 이름은 각 회사의 상표이며, 이 앱은 그 회사들과 관련이 없습니다."), Ui.t.small, Ui.c.muted, align = TextAlign.Center)
            }
        }
    }
    if (font) Sheet(tx("글꼴 라이선스"), { font = false }) { T(remember { m.host.text("licenses/NotoSerifKR-OFL.txt") }, Ui.t.small, Ui.c.muted, Modifier.padding(horizontal = 22.dp)) }
}
const val PRIVACY = "https://claude.ai/artifact/JaLhzRRS3HtuCX1e4V5The"
