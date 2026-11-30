package com.setholson.dailypuzzles

import com.setholson.dailypuzzles.model.ChessProgress
import com.setholson.dailypuzzles.ui.ChessProgressLogic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ChessMissCounterTest {

    @Test
    fun fiveConsecutiveMissesAccumulateAccurately() {
        var prog = ChessProgress(dateIso = "2026-11-29")
        repeat(5) {
            prog = ChessProgressLogic.recordMistake(prog, "2026-11-29")
        }
        assertEquals(5, prog.mistakes)
        assertEquals("5 misses", ChessProgressLogic.formatMisses(prog.mistakes))
    }

    @Test
    fun screenResumeReloadNeverRollsBackInMemoryMisses() {
        val inMemory = ChessProgress(dateIso = "2026-11-29", currentMoveIndex = 2, mistakes = 5, hintsUsed = 1)
        val staleDb = ChessProgress(dateIso = "2026-11-29", currentMoveIndex = 0, mistakes = 1, hintsUsed = 0)
        val merged = ChessProgressLogic.mergeReloadedProgress(inMemory, staleDb)
        assertEquals(5, merged.mistakes)
        assertEquals(2, merged.currentMoveIndex)
        assertEquals(1, merged.hintsUsed)
        assertFalse(merged.completed)
    }

    @Test
    fun resetMidPuzzlePreservesMistakesWhileReplayAfterSolveResets() {
        val midGame = ChessProgress(dateIso = "2026-11-29", currentMoveIndex = 2, mistakes = 5, hintsUsed = 1, completed = false)
        val afterReset = ChessProgressLogic.resetForBoard(midGame, "2026-11-29")
        assertEquals(0, afterReset.currentMoveIndex)
        assertEquals(5, afterReset.mistakes)
        assertEquals(1, afterReset.hintsUsed)
        assertFalse(afterReset.completed)

        val solved = midGame.copy(currentMoveIndex = 5, completed = true)
        val afterReplay = ChessProgressLogic.resetForBoard(solved, "2026-11-29")
        assertEquals(0, afterReplay.currentMoveIndex)
        assertEquals(0, afterReplay.mistakes)
        assertEquals(0, afterReplay.hintsUsed)
        assertFalse(afterReplay.completed)
    }
}
