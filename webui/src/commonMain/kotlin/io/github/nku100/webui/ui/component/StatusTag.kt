package io.github.nku100.webui.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nku100.webui.generated.resources.Res
import io.github.nku100.webui.generated.resources.configured
import io.github.nku100.webui.generated.resources.targeted
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

@Composable
fun AppStatusTag(
    isEnabled: Boolean,
    modifier: Modifier = Modifier,
    count: Int? = null,
) {
    val label = stringResource(if (isEnabled) Res.string.targeted else Res.string.configured)
    StatusTag(
        label = if (count == null) label else "$label $count",
        backgroundColor = if (isEnabled) colorScheme.tertiaryContainer.copy(alpha = 0.6f)
            else colorScheme.secondaryContainer.copy(alpha = 0.8f),
        contentColor = if (isEnabled) colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
            else colorScheme.onSecondaryContainer,
        modifier = modifier,
    )
}

@Composable
fun StatusTag(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight(750),
        color = contentColor,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
