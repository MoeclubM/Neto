package moe.telecom.neto.sdk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun NetoTheme(themeMode: String, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colors = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun NetoPreferenceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    NetoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp),
        content = content,
    )
}

@Composable
fun NetoSubpageHeader(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(
            onClick = onBack,
        ) { Text("← 返回") }
        Text(
            text = title,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun NetoEditPreference(
    title: String,
    value: String,
    onConfirm: (String) -> Unit,
    summary: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    var show by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(value) }
    NetoArrowPreference(
        title = title,
        summary = summary ?: value.ifBlank { "未设置" },
        onClick = {
            draft = value
            show = true
        },
    )
    NetoDialog(
        show = show,
        title = title,
        onDismissRequest = { show = false },
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            singleLine = singleLine,
            minLines = minLines,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        )
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = { show = false },
                modifier = Modifier.weight(1f),
            ) { Text("取消") }
            Spacer(Modifier.width(16.dp))
            Button(
                onClick = {
                    onConfirm(draft.trim())
                    show = false
                },
                modifier = Modifier.weight(1f),
            ) { Text("确定") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetoSpeedChartCard(
    upload: List<Long>,
    download: List<Long>,
    upBps: Long,
    downBps: Long,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val gridColor = MaterialTheme.colorScheme.outline
    val upColor = MaterialTheme.colorScheme.primary
    val downColor = MaterialTheme.colorScheme.secondary
    NetoCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "↑ ${formatNetoSpeed(upBps)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = upColor,
            )
            Text(
                text = "↓ ${formatNetoSpeed(downBps)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = downColor,
            )
        }
        if (upload.size >= 2 || download.size >= 2) {
            Spacer(Modifier.height(8.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(68.dp)) {
                drawChartGrid(gridColor)
                val peak = ((upload + download).maxOrNull() ?: 1L).coerceAtLeast(1L)
                drawSeriesLine(download, peak, downColor)
                drawSeriesLine(upload, peak, upColor)
            }
        } else {
            Text(
                text = "暂无速率采样",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetoLatencyChartCard(
    samples: List<Long>,
    currentMs: Long?,
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val gridColor = MaterialTheme.colorScheme.outline
    val lineColor = MaterialTheme.colorScheme.primary
    val label = if (currentMs != null && currentMs >= 0L) "$currentMs ms" else "- ms"
    NetoCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = lineColor,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            if (trailing != null) trailing()
        }
        Spacer(Modifier.height(8.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(68.dp)) {
            drawChartGrid(gridColor)
            val valid = samples.filter { it >= 0L }
            if (valid.size >= 2) {
                val peak = (valid.maxOrNull() ?: 100L).coerceAtLeast(1L)
                drawSeriesLine(valid, peak, lineColor)
            }
        }
    }
}

private fun DrawScope.drawChartGrid(color: Color) {
    for (i in 0..3) {
        val y = size.height * (i / 3f)
        drawLine(
            color = color.copy(alpha = 0.25f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 0.5.dp.toPx(),
        )
    }
}

private fun DrawScope.drawSeriesLine(values: List<Long>, peak: Long, color: Color) {
    if (values.size < 2) return
    val path = Path()
    values.forEachIndexed { idx, v ->
        val x = (idx.toFloat() / (values.size - 1)) * size.width
        val y = size.height * (1f - (v.toFloat() / peak.toFloat()).coerceIn(0f, 1f))
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path = path, color = color, style = Stroke(width = 2.dp.toPx()))
}
