package io.github.nku100.webui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppViewModel : ViewModel() {
    val container: AppContainer = AppContainer.create(viewModelScope)

    init {
        viewModelScope.launch {
            container.moduleController.state
                .map { it.config.targetPackages }
                .distinctUntilChanged()
                .collect { container.appsController.updateTargetPackages(it) }
        }
        container.moduleController.load()
        container.appsController.load()
        container.logsController.load()
    }
}
