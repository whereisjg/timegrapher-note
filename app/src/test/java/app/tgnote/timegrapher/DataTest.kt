package app.tgnote.timegrapher

import app.tgnote.timegrapher.core.*
import app.tgnote.timegrapher.data.*
import java.io.File
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class DataTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "wn-test-${System.nanoTime()}")
    @Before fun assets() { Catalog.load(asset("catalog.json")); Lang.load(asset("i18n.json")); Lang.code = "ko" }

    @Test fun days() {
        var d = LocalDate.of(1995, 1, 1)
        while (d.year < 2060) {
            val x = Day.of(d.year, d.monthValue, d.dayOfMonth)
            assertEquals(d.toEpochDay().toInt(), x.n); assertEquals(d.toString(), x.iso); assertEquals(x, Day.parse(x.iso)); assertEquals(d.dayOfWeek.value % 7, x.weekday)
            assertEquals(d.plusMonths(7).toEpochDay().toInt(), x.plusMonths(7).n); assertEquals(d.minusMonths(14).toEpochDay().toInt(), x.plusMonths(-14).n)
            d = d.plusDays(11)
        }
        assertNull(Day.parse("2026-02-30")); assertNull(Day.parse("2026-2-3")); assertNull(Day.parse("")); assertNull(Day.parse(null))
        assertEquals(5, Day.months(Day.of(2026, 1, 31), Day.of(2026, 7, 30)))
    }

    @Test fun texts() {
        assertEquals("+5.24", rateText(5.238)); assertEquals("−1.35", rateText(-1.35)); assertEquals("+0.00", rateText(-0.002)); assertEquals("−10.7", rateText(-10.67, 1))
        assertEquals("3년 8개월", monthsText(44)); assertEquals("2년", monthsText(24)); assertEquals("12일", sinceText(Day.of(2026, 12, 1), Day.of(2026, 12, 13)))
        Lang.code = "en"; assertEquals("Measure", tx("측정")); assertEquals("없는 문구 7", tx("없는 문구 {0}", 7)); assertEquals("21,600", intText(21600))
        Lang.code = "de"; assertEquals("21.600", intText(21600))
    }

    /** what the first (HTML) version wrote */
    private val old = """{"app":"watchnote","v":1,"at":"2026-12-22T02:20:00.000Z","cal":"1.5",
      "watches":[{"id":"w1732000000000","name":"카키","mov":"21600|52","bph":"21600","la":52,"stamp":"","bought":"2024-03-02","price":890000,"service":"","svcYears":5,"photo":"","dial":"black","memo":"메모"},
        {"id":"w2","name":"문워치","model":"omega-speedmaster-professional","mov":"om3861|21600|38","bph":"auto","la":38,"photo":"javascript:alert(1)"},{"id":7,"name":"번호가 틀림"},{"id":"w2","name":"같은 번호"},null],
      "log":[{"ts":1734800000000,"wid":"w2","watch":"문워치","pos":"6시 아래","rate":1.5,"amp":null,"be":"x","bph":21600,"snr":80},{"ts":1734000000000,"watch":"카키","pos":"다이얼 위","rate":-0.8,"rateErr":0.1,"amp":297,"be":0.46,"bph":21600,"mv":1},{"ts":5,"rate":"많이"}],
      "wear":[{"d":"2026-12-01","wid":"w2"},{"d":"2026-11-30","wid":"w2"},{"d":"어제","wid":"w2"}]}"""

    @Test fun oldBackup() {
        val b = Backup.read(old)!!
        assertEquals(listOf("카키", "문워치"), b.watches.map { it.name }); assertEquals(1.5, b.cal!!, 0.0); assertEquals(1797906000000L, b.at)
        val (k, m) = b.watches
        assertEquals("miyota8|21600|52", k.mov); assertEquals(21600, k.bph); assertEquals(Day.of(2024, 3, 2), k.bought); assertNull(k.service); assertEquals(890000L, k.price)
        assertEquals("om3861|21600|36", m.mov); assertEquals(36.0, m.la, 0.0); assertNull(m.bph); assertEquals("", m.photo); assertEquals("ivory", m.dial)
        val s = Store(dir); s.replace(b)
        assertEquals(listOf(1734000000000, 1734800000000), s.log.map { it.ts })
        assertEquals("w1732000000000", s.log[0].wid); assertTrue(s.log[0].moved); assertNull(s.log[1].be)   // the name found its watch
        assertEquals(listOf("2026-11-30", "2026-12-01"), s.wear.map { it.day.iso }); assertEquals(1.5, s.settings.cal, 0.0)
        s.flush(); val r = Store(dir)
        assertEquals(s.watches, r.watches); assertEquals(s.log, r.log); assertEquals(s.wear, r.wear); assertEquals(s.settings, r.settings)
        val again = Backup.read(Backup.write(r, 1797906000000L))!!
        assertEquals(r.watches, again.watches); assertEquals(r.log, again.log); assertEquals(r.wear, again.wear); assertEquals(1797906000000L, again.at)
        assertNull(Backup.read("{}")); assertNull(Backup.read("사진")); assertNull(Backup.read("""{"app":"watchnote","watches":{}}"""))
    }

    /** the browser storage of the first version */
    private fun page(vararg more: Pair<String, String>) = JSONObject().apply {
        val o = JSONObject(old); put("tg-watches-v1", o.getJSONArray("watches").toString()); put("tg-log-v1", o.getJSONArray("log").toString()); put("tg-wear-v1", o.getJSONArray("wear").toString())
        for ((k, v) in more) put(k, v)
    }

    @Test fun cutNames() {
        fun name(n: String, model: String) = Watch.of(JSONObject().put("id", "a").put("name", n).put("model", model))!!.name
        assertEquals("Panerai Luminor Base 8 Giorni", name("Panerai Luminor Base 8 Giorni (PAM00914,", "panerai-luminor-base-8-giorni"))
        assertEquals("Panerai Luminor Base 8 Giorni (PAM00914)", name("Panerai Luminor Base 8 Giorni (PAM00914)", "panerai-luminor-base-8-giorni")); assertEquals("내 시계 (선물", name("내 시계 (선물", "x"))
    }

    @Test fun firstVersion() {
        val keys = page("tg-lang" to "de", "tg-dur" to "120", "tg-cal" to "-1.5", "tg-cur-watch" to "w2", "tg-remind" to "1", "tg-wearnote" to "0", "tg-wsper" to "365", "tg-share" to "1", "tg-device" to "d-1", "tg-tab" to "lib", "tg-share-q" to "[{}]")
        val s = Store(dir); assertTrue(s.takeOld(keys))
        assertEquals(listOf("카키", "문워치"), s.watches.map { it.name }); assertEquals(2, s.log.size); assertEquals("w1732000000000", s.log[0].wid); assertEquals(2, s.wear.size)
        assertEquals(Settings(lang = "de", seconds = 120, cal = -1.5, watch = "w2", remind = true, wearDays = 365, share = true, device = "d-1", moved = true), s.settings)
        s.flush(); assertEquals(s.settings, Store(dir).settings)
        // installed but never used, or values nobody can read
        val e = Store(File(dir, "e")); assertTrue(e.takeOld(JSONObject().put("tg-watches-v1", "[").put("tg-cal", "").put("tg-dur", "7"))); assertEquals(Settings(moved = true), e.settings)
        // taken over later, after some use of the new version: what is there stays
        val n = Store(File(dir, "n")); n.put(Watch("w9", "새 시계")); n.add(Rec(1797000000000, "w9", "새 시계", Pos.UP.key, 3.0)); n.toggleWear(Day.of(2026, 12, 1), "w9"); n.set { it.copy(cal = 0.7) }
        assertTrue(n.takeOld(keys)); assertTrue(n.takeOld(keys))   // a second time changes nothing
        assertEquals(listOf("새 시계", "카키", "문워치"), n.watches.map { it.name }); assertEquals(3, n.log.size); assertEquals(3, n.wear.size); assertTrue(n.log.zipWithNext().all { (a, c) -> a.ts < c.ts })
        assertEquals(0.7, n.settings.cal, 0.0); assertFalse(n.settings.share); assertEquals("d-1", n.settings.device)
    }

    @Test fun fullStorage() {
        val s = Store(dir); val block = File(dir, "watches.json.tmp"); block.mkdirs()   // nothing can be written there
        s.put(Watch("a", "하나")); assertFalse(s.flush()); assertTrue(s.failed); assertFalse(s.takeOld(page())); assertFalse(s.settings.moved)
        block.delete(); s.set { it.copy(cal = 2.0) }                                    // the next change takes the lost one along
        assertTrue(s.flush()); assertFalse(s.failed); assertEquals(3, Store(dir).watches.size)
    }

    @Test fun editing() {
        val s = Store(dir); s.put(Watch("a", "하나")); s.put(Watch("b", "둘")); s.add(Rec(10, "a", "하나", Pos.UP.key, 1.0)); s.add(Rec(20, "b", "둘", Pos.UP.key, 2.0))
        s.put(s.watch("a")!!.copy(name = "하나 새 이름")); assertEquals(listOf("하나 새 이름", "둘"), s.log.map { it.watch })
        val a = s.watch("a")!!; s.remove("a"); assertEquals(2, s.log.size); s.restore(a, 0); assertEquals(listOf("a", "b"), s.watches.map { it.id })
        s.set { it.copy(queue = listOf(Queued(10, "{}"), Queued(20, "{}"))) }; s.delete(setOf(10L)); assertEquals(listOf(20L), s.log.map { it.ts }); assertEquals(listOf(20L), s.settings.queue.map { it.ts })
        assertTrue(s.flush()); assertFalse(s.failed); assertEquals(s.settings, Store(dir).settings)
    }

    /** undo tapped twice, or a list that already holds a record twice: the screens name rows by the time stamp */
    @Test fun oneRecordPerTimeStamp() {
        val s = Store(dir); val r = Rec(10, null, "a", "다이얼 위", 1.0); s.add(r); s.add(r); s.add(r.copy(rate = 2.0)); assertEquals(listOf(2.0), s.log.map { it.rate }); s.flush()
        val f = File(dir, "log.json"); assertTrue(f.exists()); val one = f.readText().trim().removePrefix("[").removeSuffix("]"); f.writeText("[$one,$one]"); assertEquals(1, Store(dir).log.size)
    }

    @Test fun unreadableFileIsKept() {
        dir.mkdirs(); File(dir, "log.json").writeText("[{\"ts\":"); val s = Store(dir)
        assertTrue(s.log.isEmpty()); assertTrue(File(dir, "log.json.bad").exists())
    }

    @Test fun catalogue() {
        assertTrue(Catalog.models.size > 100); assertTrue(Catalog.models.all { it.movs.isNotEmpty() }); assertEquals(Catalog.models.size, Catalog.models.map { it.id }.distinct().size)
        assertEquals("u-hamiltonkhakipioneer", Catalog.customKey("Hamilton Khaki Pioneer")); assertEquals("u-k" + customHash("세이코알피니스트"), Catalog.customKey("세이코 알피니스트"))
        for (q in listOf("튜더 블랙베이", "튜더블랙베이", "チューダー ブラックベイ", "帝舵碧湾", "tudor black-bay", "블랙 베이")) assertTrue(q, Catalog.find(q).let { l -> l.size >= 4 && l.all { "Black Bay" in it.full } })
        assertTrue(Catalog.find("오메가 스피드마스터").let { l -> l.any { it.name == "Speedmaster Professional" } && l.all { "Omega Speedmaster" in it.full } }); assertTrue(Catalog.find("없는시계").isEmpty()); assertEquals(Catalog.models.size, Catalog.find("  ").size)
        assertEquals(Catalog.brands.toSet(), BRANDS.keys); for (k in SERIES.keys) assertTrue(k, Catalog.models.any { k in it.name })
        for (x in Catalog.models) { assertTrue(x.id, Regex("[a-z0-9][a-z0-9-]{1,39}").matches(x.id)); assertTrue(x.full, x in Catalog.find(x.full)) }
        for ((q, n) in listOf("로얄오크 점보" to "Royal Oak Jumbo", "파텍 노틸러스" to "Nautilus", "hermes" to "Hermès", "glashutte seaq" to "SeaQ", "レベルソ" to "Reverso", "百达翡丽" to "Calatrava", "롤렉스 데이데이트" to "Day-Date")) assertTrue(q, Catalog.find(q).any { n in it.full })
        assertTrue(Catalog.movements.filter { it.fits("미요타") }.size == 2); assertTrue(Catalog.movements.single { it.fits("2824") }.bph == 28800)
        // the ETA 2801 was listed with the wrong beat rate; the Hamilton H-50 filed under it really beats 21,600
        fun fixed(name: String, brand: String) = Watch.fixMovement(Watch(id = "a", name = name, brand = brand, mov = "eta2801|21600|50", bph = 21600))
        assertEquals("eta2801|28800|50", fixed("막스빌", "Junghans").mov); assertNull(fixed("막스빌", "Junghans").bph); assertEquals("h50|21600|", fixed("카키", "Hamilton").mov); assertEquals(21600, fixed("카키", "Hamilton").bph)
        assertEquals("h50|21600|", Watch.fixMovement(Watch(id = "a", name = "아버지 시계", modelText = "해밀턴 카키필드", mov = "eta2801|21600|50", bph = 21600)).mov)
        // several movements: what they share is filled in, and a Co-Axial is always known as one
        fun both(id: String) = Catalog.model(id)!!.let { it.bph to it.la }
        assertEquals(null to 38.0, both("omega-seamaster-300m")); assertEquals(null to 38.0, both("omega-seamaster-aqua-terra")); assertEquals(21600 to null, Catalog.models.single { it.full == "Omega Speedmaster Professional" }.let { it.bph to it.la })
        Watch.fixMovement(Watch(id = "a", name = "파네라이", brand = "Panerai", model = "panerai-luminor-marina-6497", mov = "unitas6497|18000|", bph = 18000)).let { assertEquals("eta64972|21600|", it.mov); assertNull(it.bph); assertNotNull(Catalog.movement(it.mov)) }
        for ((q, n) in listOf("루이비통 땅부르" to "Tambour", "롤렉스 랜드드웰러" to "Land-Dweller", "梅花" to "Titoni", "union glashutte" to "Noramis", "프랭크 뮬러" to "Vanguard")) assertTrue(q, Catalog.find(q).any { n in it.full })
        assertFalse(Catalog.labelOk("me@home")); assertFalse(Catalog.labelOk("전화 01012345678")); assertTrue(Catalog.labelOk("Seiko 5 (SNK809)"))
    }
    private fun customHash(t: String): String { var h = 2166136261L; for (c in t) h = ((h xor c.code.toLong()) * 16777619L) and 0xffffffffL; return h.toString(36) }
}

fun asset(name: String): String = generateSequence(File("").absoluteFile) { it.parentFile }.flatMap { sequenceOf(File(it, "src/main/assets/$name"), File(it, "app/src/main/assets/$name")) }.first { it.exists() }.readText()
