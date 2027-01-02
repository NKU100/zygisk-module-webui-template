package io.github.nku100.webui.app

import io.github.nku100.webui.data.ConfigRepository
import io.github.nku100.webui.data.LogRepository
import io.github.nku100.webui.data.ModuleRepository
import io.github.nku100.webui.data.PackageActions
import io.github.nku100.webui.data.PackageRepository
import io.github.nku100.webui.data.PlatformCommandRunner
import io.github.nku100.webui.data.PlatformFileStore
import io.github.nku100.webui.data.PlatformLogFileStore
import io.github.nku100.webui.data.PlatformPackageInventory
import io.github.nku100.webui.data.updateModuleDescription
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.config_conflict
import io.github.nku100.webui.platform.PlatformBridge
import io.github.nku100.webui.platform.RootAccess
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.getString

class AppContainer(
    val moduleController: ModuleController,
    val appsController: AppsController,
    val logsController: LogsController,
    val packageActions: PackageActions,
) {
    companion object {
        fun create(scope: CoroutineScope): AppContainer {
            val moduleController = ModuleController(
                configRepository = ConfigRepository(PlatformFileStore),
                moduleRepository = ModuleRepository(PlatformFileStore),
                rootEnvironment = { RootAccess.environment(PlatformCommandRunner::exec) },
                toast = PlatformBridge::toast,
                scope = scope,
                updateDescription = ::updateModuleDescription,
                notifyConflict = { PlatformBridge.toast(getString(Res.string.config_conflict)) },
            )
            return AppContainer(
                moduleController = moduleController,
                appsController = AppsController(
                    packages = PackageRepository(PlatformPackageInventory),
                    scope = scope,
                ),
                logsController = LogsController(
                    repository = LogRepository(PlatformLogFileStore),
                    toast = PlatformBridge::toast,
                    scope = scope,
                ),
                packageActions = PackageActions(
                    scope = scope,
                    commands = PlatformCommandRunner,
                    toast = PlatformBridge::toast,
                ),
            )
        }
    }
}
