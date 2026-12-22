package app.pasito.intervalos

import org.junit.Assert.*
import org.junit.Test

class IntervalsTest {
    private val plan = Plan(0, 3, 2, 2, 0)
    private val session = Session("id", 345, plan, 1000)

    @Test fun example() {
        val p = Plan()
        assertEquals(2130, p.total())
        assertEquals("35:30", clock(p.total()))
        assertEquals(listOf(0,1,1,2,2,3,3,0), p.steps().map { it.block })
        assertEquals(Phase.Warm, p.steps().first().phase)
        assertEquals(Phase.Cool, p.steps().last().phase)
        assertEquals(Phase.Walk, p.steps()[6].phase)
    }

    @Test fun optionalEnds() {
        assertEquals(listOf(Phase.Run, Phase.Walk, Phase.Run, Phase.Walk), plan.steps().map { it.phase })
        assertEquals(11, plan.copy(warm = 1).steps().sumOf { it.seconds })
        assertEquals(11, plan.copy(cool = 1).steps().sumOf { it.seconds })
    }

    @Test fun limits() {
        assertEquals(219600, Plan(1800,3600,3600,30,1800).total())
        assertEquals(2, Plan(0,1,1,1,0).total())
        for (bad in listOf<() -> Plan>(
            { Plan(warm = -1) }, { Plan(cool = 1801) }, { Plan(run = 0) },
            { Plan(walk = 3601) }, { Plan(blocks = 0) }, { Plan(blocks = 31) }
        )) assertThrows(IllegalArgumentException::class.java) { bad() }
    }

    @Test fun tickIsIndependentOfFrequency() {
        val delayed = session.tick(9300)
        assertEquals(delayed, (1000L..9300L step 100L).fold(session) { s, t -> s.tick(t) })
        assertEquals(3, delayed.index)
        assertEquals(300L, delayed.inStep)
        assertEquals(2, delayed.remaining)
    }

    @Test fun pauseAndResumeKeepFractions() {
        val paused = session.pause(2450)
        assertEquals(paused, paused.tick(8000))
        val next = paused.resume(9000).tick(10550)
        assertEquals(1, next.index)
        assertEquals(3000L, next.active)
    }

    @Test fun skipCountsOnlyRealTime() {
        val next = session.pause(1200).skip(9000)
        assertEquals(Status.Paused, next.status)
        assertEquals(0L, next.inStep)
        val end = next.resume(10000).tick(19000)
        assertEquals(Status.Partial, end.status)
        assertEquals(7200L, end.active)
    }

    @Test fun skipOnBoundaryDoesNotSkipTwoSteps() {
        assertEquals(session.tick(4000), session.skip(4000))
    }

    @Test fun endIsStable() {
        val end = session.tick(80000)
        assertEquals(Status.Complete, end.status)
        assertEquals(10000L, end.active)
        assertEquals(end, end.pause(90000).resume(95000).finish(96000))
        assertEquals(Status.Partial, session.finish(1300).status)
        assertEquals(Status.Partial, session.tick(9050).skip(9100).status)
    }

    @Test fun changesApplyToNextSession() {
        val edited = plan.copy(blocks = 10)
        assertNotEquals(edited.total(), session.plan.total())
        assertEquals(Status.Complete, session.tick(11000).status)
    }

    @Test fun processDeathFreezesAtCheckpoint() {
        val recovered = session.tick(6000).recover()
        assertEquals(Status.Interrupted, recovered.status)
        assertEquals(5000L, recovered.tick(41000).active)
        assertEquals(6000L, recovered.resume(100).tick(1100).active)
    }

    @Test fun countdownDoesNotCountOrSkipRun() {
        val ready = session.copy(prepMs = 5000)
        assertEquals(0L, ready.tick(5999).active)
        assertEquals(Phase.Run, ready.skip(2500).step.phase)
        assertFalse(ready.skip(3000).skipped)
        val end = ready.tick(18000)
        assertEquals(6000L, end.runMs)
        assertEquals(4000L, end.walkMs)
        assertEquals(10000L, end.active)
        val pause = ready.pause(2000)
        assertEquals(4000L, pause.prepMs)
        assertEquals(1L, pause.resume(3000).tick(7001).active)
    }

    @Test fun actualPhaseTotalsAfterSkip() {
        val end = session.skip(2000).tick(20000)
        assertEquals(4000L, end.runMs)
        assertEquals(4000L, end.walkMs)
        assertEquals(8000L, end.active)
    }

    @Test fun compareWeeksFromMonday() {
        val monday = java.time.LocalDate.of(2026, 3, 2)
        val workouts = listOf(-8L, -1L, 0L, 2L).map {
            session.copy(started = monday.plusDays(it).atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli()).tick(11000).record(true)
        }
        assertEquals(Week(2, 20000, 10000, 12000, 8000, false), weekly(workouts, monday.plusDays(3)))
    }

    @Test fun detailedSpeech() {
        val s = session.copy(plan = Plan(warm = 0))
        assertEquals("Bloque 1 de 3. Empieza a correr durante 7 minutos.", s.instruction(true))
        assertEquals("Comienza a caminar durante un minuto y 30 segundos.", s.tick(421000).instruction(true))
        assertEquals("Empieza a correr", s.instruction(false))
    }
}
