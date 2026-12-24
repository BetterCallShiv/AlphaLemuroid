package com.swordfish.lemuroid.app.shared.startup

import android.content.Context
import androidx.startup.Initializer
import androidx.work.WorkManagerInitializer
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.savesync.SaveSyncWork
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.lib.storage.DataFolderCleanupWork
import com.swordfish.lemuroid.lib.storage.NomediaManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

class MainProcessInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        Timber.i("Requested initialization of main process tasks")
        SaveSyncWork.enqueueAutoWork(context, 0)
        if (TVHelper.isTV(context)) {
            LibraryIndexScheduler.scheduleCoreUpdate(context)
        }
        val appContext = context.applicationContext
        DataFolderCleanupWork.scheduleIfPending(appContext)
        CoroutineScope(Dispatchers.IO).launch {
            NomediaManager.ensureAllProtectedNomedia(appContext)
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> {
        return listOf(WorkManagerInitializer::class.java, DebugInitializer::class.java)
    }
}
