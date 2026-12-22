package app.tgnote.timegrapher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.tx

/** what pro adds, the two ways to pay, and exactly what will be charged */
@Composable
fun ProPage() {
    val m = LocalApp.current; val s = m.shop; var year by remember { mutableStateOf(true) }
    BoxWithConstraints { val low = maxHeight < 800.dp; Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar("", { m.back() }, close = true)
        Column(Modifier.weight(1f).fillMaxWidth().fadeBelow().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 520.dp).padding(horizontal = SIDE).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // on a low screen the prices matter more than the picture
                if (!low) { Row(horizontalArrangement = Arrangement.spacedBy((-22).dp), verticalAlignment = Alignment.CenterVertically) { Dial("blue", 66.dp); Dial("black", 90.dp); Dial("green", 66.dp) }; Gap(12.dp) }
                T(tx("워치노트 프로"), Ui.t.screen, align = TextAlign.Center); Gap(4.dp)
                T(if (s.pro) tx("모든 기능을 쓰고 있습니다.") else tx("가진 시계를 모두, 오래 지켜보세요."), Ui.t.body, Ui.c.muted, align = TextAlign.Center); Gap(14.dp)
                Compare()
                if (!s.pro) {
                    Gap(12.dp)
                    Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
                        Plan(tx("연 구독"), s.yearly, tx("1년마다"), if (s.perMonth.isNotEmpty()) tx("한 달에 {0}꼴", s.perMonth) else null, if (s.save > 0) tx("{0}% 할인", s.save) else null, year) { year = true }
                        Plan(tx("월 구독"), s.monthly, tx("매달"), null, null, !year) { year = false }
                    }
                }
            }
        }
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = SIDE).padding(top = 8.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (s.pro) { if (s.subscribed) Secondary(tx("구독 관리"), Modifier.fillMaxWidth()) { m.host.manage() }; return@Column }
            val price = if (year) s.yearly else s.monthly
            Primary(if (s.trial > 0) tx("{0}일 무료로 시작하기", s.trial) else tx("구독 시작하기"), Modifier.fillMaxWidth()) { m.host.buy(if (year) "yearly" else "monthly") }; Gap(8.dp)
            // the full terms next to the button: what, when, how to stop
            T(listOf(
                if (price.isEmpty()) tx("가격은 구글 플레이에 연결되면 보입니다.") else if (s.trial > 0) tx(if (year) "{0}일 뒤부터 1년마다 {1}씩 자동으로 결제됩니다. 그 전에 해지하면 요금이 나가지 않습니다." else "{0}일 뒤부터 매달 {1}씩 자동으로 결제됩니다. 그 전에 해지하면 요금이 나가지 않습니다.", s.trial, price)
                else tx(if (year) "1년마다 {0}씩 자동으로 결제됩니다." else "매달 {0}씩 자동으로 결제됩니다.", price),
                tx("구글 플레이에서 언제든 해지할 수 있고, 해지해도 기록은 지워지지 않습니다.")).joinToString(" "), Ui.t.small, Ui.c.muted, align = TextAlign.Center)
        }
    } }
}

@Composable
private fun Compare() = Card(pad = PaddingValues(vertical = 6.dp)) {
    @Composable fun Row3(a: String, b: @Composable () -> Unit, c: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(start = 18.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { T(a, Ui.t.label, modifier = Modifier.weight(1f)); Box(Modifier.width(78.dp), Alignment.Center) { b() }; Box(Modifier.width(82.dp), Alignment.Center) { c() } }
    @Composable fun W(s: String, pro: Boolean = false) = Fit(s, Ui.t.label, if (pro) Ui.c.gold else Ui.c.muted, align = TextAlign.Center, max = 2)
    @Composable fun Yes(pro: Boolean = false) = Ic(Icon.Check, tx("포함"), 18.dp, if (pro) Ui.c.gold else Ui.c.muted)
    @Composable fun No() = Box(Modifier.size(10.dp, 1.5.dp).background(Ui.c.faint))
    Row3("", { W(tx("무료")) }, { Box(Modifier.clip(PILL).background(Ui.c.fill).padding(horizontal = 14.dp, vertical = 3.dp)) { T(tx("프로"), Ui.t.label, Ui.c.onFill) } }); Line()
    Row3(tx("시계 등록"), { W(tx("1개")) }, { W(tx("무제한"), true) }); Line(Modifier.padding(start = 18.dp))
    Row3(tx("측정 기록"), { W(tx("최근 5개")) }, { W(tx("무제한"), true) }); Line(Modifier.padding(start = 18.dp))
    Row3(tx("자세별 비교"), { No() }, { Yes(true) }); Line(Modifier.padding(start = 18.dp))
    Row3(tx("착용 통계"), { W(tx("순위만")) }, { W(tx("전체"), true) }); Line(Modifier.padding(start = 18.dp))
    Row3(tx("약한 소리 측정"), { No() }, { Yes(true) }); Line(Modifier.padding(start = 18.dp))
    Row3(tx("평소와 달라지면 안내"), { Yes() }, { Yes(true) }); Line(Modifier.padding(start = 18.dp))
    Row3(tx("측정, 결과 이미지, 백업, 착용 달력"), { Yes() }, { Yes(true) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Plan(name: String, price: String, per: String, sub: String?, tag: String?, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp); val bd by animateColorAsState(if (on) Ui.c.fill else Ui.c.line); val bg by animateColorAsState(if (on) Ui.c.raised else Ui.c.surface.copy(alpha = 0.6f))
    Row(Modifier.fillMaxWidth().clip(shape).background(bg).border(if (on) 2.dp else 1.dp, bd, shape).selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (on) Ui.c.fill else Ui.c.faint, CircleShape), Alignment.Center) { if (on) Box(Modifier.size(11.dp).clip(CircleShape).background(Ui.c.fill)) }
        GapW(14.dp)
        Column(Modifier.weight(1f)) { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { Fit(name, Ui.t.bodyB); if (tag != null) Tag(tag, Tone.OK) }; if (sub != null) T(sub, Ui.t.small, Ui.c.muted) }
        GapW(10.dp); Column(horizontalAlignment = Alignment.End) { T(price.ifEmpty { "—" }, Ui.t.num, max = 1); T(per, Ui.t.tiny, Ui.c.muted) }
    }
}
