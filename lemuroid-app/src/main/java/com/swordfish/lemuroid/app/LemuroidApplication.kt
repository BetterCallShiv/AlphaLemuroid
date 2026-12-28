package com.swordfish.lemuroid.app

import android.annotation.SuppressLint
import android.content.Context
import androidx.startup.AppInitializer
import androidx.work.ListenableWorker
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.google.android.material.color.DynamicColors
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppThemeOption
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.startup.DebugInitializer
import com.swordfish.lemuroid.app.shared.startup.GameProcessInitializer
import com.swordfish.lemuroid.app.shared.startup.MainProcessInitializer
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.utils.android.isGameProcess
import com.swordfish.lemuroid.app.utils.android.isMainProcess
import com.swordfish.lemuroid.ext.feature.context.ContextHandler
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.HasWorkerInjector
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import dagger.Lazy
import dagger.android.AndroidInjector
import dagger.android.DispatchingAndroidInjector
import dagger.android.support.DaggerApplication
import javax.inject.Inject

class LemuroidApplication : DaggerApplication(), HasWorkerInjector, ImageLoaderFactory {
    @Inject
    lateinit var workerInjector: DispatchingAndroidInjector<ListenableWorker>

    @Inject
    lateinit var retrogradeDatabase: Lazy<RetrogradeDatabase>

    @SuppressLint("CheckResult")
    override fun onCreate() {
        CoresSelection.deviceSupportCheck = { coreId -> VulkanCoreRegistry.canRunOnDevice(this, coreId) }
        super.onCreate()
        GameIcons.dataFileDaoProvider = { retrogradeDatabase.get().dataFileDao() }

        val initializeComponent =
            when {
                isMainProcess() -> MainProcessInitializer::class.java
                isGameProcess() -> GameProcessInitializer::class.java
                else -> DebugInitializer::class.java
            }

        AppInitializer.getInstance(this).initializeComponent(initializeComponent)

        DynamicColors.applyToActivitiesIfAvailable(
            this,
            DynamicColors.Precondition { activity, _ ->
                AppThemeOption.readSelectedOption(activity) == AppThemeOption.DYNAMIC
            },
        )
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        ContextHandler.attachBaseContext(base)
    }

    override fun applicationInjector(): AndroidInjector<out DaggerApplication> {
        return DaggerLemuroidApplicationComponent.builder().create(this)
    }

    override fun workerInjector(): AndroidInjector<ListenableWorker> = workerInjector

    override fun newImageLoader(): ImageLoader {
        return CoverUtils.buildImageLoader(applicationContext)
    }
}
