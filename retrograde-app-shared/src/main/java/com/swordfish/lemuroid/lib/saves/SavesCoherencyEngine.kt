package com.swordfish.lemuroid.lib.saves

import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import timber.log.Timber

/*
   Why does this class exist? Because shit happens and we want to make sure we are prepared.
   This is the issue:

   User enables auto-save, plays, disables auto-save, plays for 10h, saves in game, re-enables
   auto-save and loses 10h worth of game.

   If we detect a more recent SRAM file, we basically avoid loading the state. This is also handy,
   if different cores share the same SRAM file. */
class SavesCoherencyEngine(val savesManager: SavesManager, val statesManager: StatesManager) {
    suspend fun shouldDiscardAutoSaveState(
        game: Game,
        coreID: CoreID,
        // TODO Get rid of it when desmume is removed
        sramTimestampOverride: Long? = null,
    ): Boolean {
        val autoSRAM =
            if (sramTimestampOverride != null) {
                SaveInfo(true, sramTimestampOverride)
            } else if (coreID == CoreID.NANO_J2ME) {
                savesManager.getJavaGameSaveInfo(game)
            } else {
                savesManager.getSaveRAMInfo(game)
            }
        val autoSave = statesManager.getAutoSaveInfo(game, coreID)
        val isOutdated = autoSRAM.exists && autoSave.exists && autoSRAM.date > autoSave.date + TOLERANCE
        if (isOutdated && coreID == CoreID.NANO_J2ME) {
            Timber.i("Auto save of %s is older than the saves of the game (%d < %d)", game.fileName, autoSave.date, autoSRAM.date)
        }
        return isOutdated
    }

    companion object {
        private const val TOLERANCE = 30L * 1000L
    }
}
