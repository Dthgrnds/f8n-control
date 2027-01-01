package app.liuku.core

import kotlin.test.*

class TakeLogTest {
    private class Memory : TakeStore { val files = sortedMapOf<Long, String>(); override fun load() = files.values.toList(); override fun save(id: Long, text: String) { files[id] = text } }
    private val disk = Memory()
    private val sim = SimulatedDriver()
    private val s = Session(sim)
    private var now = 1_000_000L
    private var log = TakeLog(disk) { now }
    private fun run(ms: Long) = repeat((ms / 50).toInt()) { now += 50; log.update(now, s.poll(now)) }

    @Test fun aTakeBeginsAndEndsWithTheRecorder() {
        run(1000); assertNull(log.current); s.rec(); run(10_500); s.stop(); run(2000)
        val t = log.takes.single(); assertEquals("12A" to 4, t.scene to t.number); assertEquals(10.5, t.length, .7); assertEquals(setOf(1, 2, 3, 4, 5), t.armed); assertNotNull(t.timecode)
        assertTrue(t.wave.size in 95..115); assertTrue(t.wave.peak(0, t.wave.size) > 40); assertFalse(log.open)
        s.rec(); run(1000); assertEquals(listOf<Int?>(4, 5), log.takes.map { it.number })
    }

    @Test fun notesBeforeTheFirstRecordingBelongToTheTakeShown() {
        run(500); assertNull(log.forNotes(s.view)); val id = log.ensure(s.view); assertEquals(3, log[id]!!.number); log.toggle(id, NoteMark.NG)
        s.rec(); run(1000); assertEquals(emptySet(), log[log.current]!!.marks); assertEquals(setOf(NoteMark.NG), log.takes[0].marks)
    }

    @Test fun aLostLinkDoesNotSplitTheTake() {
        run(500); s.rec(); run(10_000); sim.linkUp = false; run(20_000); assertTrue(s.view.lost); val n = log.disturb(log.current, 25.0); assertNotNull(n)
        sim.linkUp = true; run(8000); assertFalse(s.view.lost); assertEquals(1, log.takes.size); assertEquals(38.0, log.takes[0].length, 2.0); assertEquals(25.0, log.takes[0].disturbances[0].from)
    }

    @Test fun anotherTakeAfterALostLinkIsNew() {
        run(500); s.rec(); run(60_000); sim.linkUp = false; run(10_000)
        // Stopped and started again on the recorder itself meanwhile.
        sim.linkUp = true; sim.send(Command.Stop); sim.poll(now + 200); sim.send(Command.Rec); sim.poll(now + 400); run(8000)
        assertEquals(2, log.takes.size)
    }

    @Test fun nothingIsLostInACrash() {
        run(500); s.rec(); run(5000); val id = log.current!!
        val a = log.disturb(id, 3.0, 1.0)!!; log.change(id, a) { it.copy(source = Source.WIND, channels = setOf(5, 1), text = "Gust, \"strong\"\n\ttab \\n") }
        log.edit(id) { it.copy(text = "Line 1\nLine 2", claps = listOf("10:00:00:01")) }; log.toggle(id, NoteMark.ROOM_TONE); run(11_000)
        val again = TakeLog(disk) { now }; val t = again.takes.single()
        assertEquals(log[id]!!.copy(wave = t.wave, length = t.length), t); assertTrue(t.wave.size > 100)
        assertEquals(Disturbance(a, 1.0, 3.0, Source.WIND, setOf(1, 5), "Gust, \"strong\"\n\ttab \\n"), t.disturbances.single())
        assertEquals("ROOM TONE, Line 1\nLine 2", t.note)
        log.remove(id, a); assertTrue(TakeLog(disk).takes.single().disturbances.isEmpty())
    }

    @Test fun aDamagedFileKeepsWhatCanBeRead() {
        val t = TakeText.read("take\t5\nscene\t7B\ndisturbance\tx\nlength\tabc\nnumber\t2\nwave\t***")!!
        assertEquals("7B" to 2, t.scene to t.number); assertNull(TakeText.read("")); assertNull(TakeText.read("rubbish"))
    }

    @Test fun reportIsSafeForSpreadsheets() {
        val csv = Report.csv(listOf(Take(1, "12A", 3, "10:00:00:00", 65.0, text = "=HYPERLINK(1)", disturbances = listOf(Disturbance(1, 5.0, 9.0, Source.PLANE, setOf(2, 1), "a, b")))), { "2026-12-31" }, { it.name })
        val lines = csv.trim().split("\r\n"); assertEquals(3, lines.size)
        assertTrue("'=HYPERLINK(1)" in lines[1]); assertTrue(lines[1].startsWith("2026-12-31,12A,3,10:00:00:00,01:05,")); assertTrue(lines[2].endsWith("00:05,00:09,PLANE,1 2,\"a, b\""))
    }

    @Test fun severalRecorders() {
        val t = Take(5, "1", 2, parts = listOf(Part("F8n", Part.Has.RECORDED), Part("A", Part.Has.MISSING), Part("B", Part.Has.LOST), Part("C", Part.Has.RECORDED, 2530)),
            disturbances = listOf(Disturbance(1, 1.0, 1.0, Source.CLOTH, setOf(2, 11))))
        assertEquals(t.parts, TakeText.read(TakeText.write(t))!!.parts)
        val csv = Report.csv(listOf(t), { "day" }, { "cloth" })
        assertTrue("\"F8n recorded, A missing, B contact lost, C from 42:10\"" in csv, csv); assertTrue("2 A" in csv, csv)
        assertFalse("Recorders" in Report.csv(listOf(t.copy(parts = emptyList())), { "day" }, { "cloth" }))
    }
}
