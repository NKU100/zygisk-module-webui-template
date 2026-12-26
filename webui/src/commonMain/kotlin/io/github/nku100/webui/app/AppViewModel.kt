package io.github.nku100.webui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.nku100.webui.data.configuredPackages
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppViewModel : ViewModel() {
    val container: AppContainer = AppContainer.create(viewModelScope)

    init {
        viewModelScope.launch {
            container.moduleController.state
                .map { state ->
                    state.config.targetPackages to state.config.configuredPackages()
                }
                .distinctUntilChanged()
                .collect { (targets, configured) ->
                    container.appsController.updateProfilePackages(targets, configured)
                }
        }
        container.moduleController.load()
        container.appsController.load()
    }
}
