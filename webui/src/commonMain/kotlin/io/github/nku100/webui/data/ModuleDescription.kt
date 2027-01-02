package io.github.nku100.webui.data

import io.github.nku100.webui.ModuleInfo
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.module_description
import io.github.nku100.webui.generated.resources.module_description_enabled
import io.github.nku100.webui.generated.resources.module_description_error
import io.github.nku100.webui.generated.resources.status_disabled
import org.jetbrains.compose.resources.getString

internal suspend fun updateModuleDescription(config: ModuleConfig?) {
    val status = when {
        config == null -> "⚠️" + getString(Res.string.module_description_error)
        !config.enabled -> "⏸️" + getString(Res.string.status_disabled)
        else -> "✅" + getString(Res.string.module_description_enabled, config.targetPackages.size)
    }
    val text = "[$status] ${getString(Res.string.module_description)}"
    PlatformCommandRunner.exec(descriptionCommand(text, configError = config == null))
}

internal fun descriptionCommand(text: String, configError: Boolean): String {
    require(text.isNotBlank() && text.none { it == '\r' || it == '\n' || it == '\u0000' })
    val script = "/data/adb/modules/${ModuleInfo.MODULE_ID}/description.sh"
    val action = if (configError) "error" else "set"
    return "sh ${shellQuote(script)} $action ${shellQuote(text)}"
}
