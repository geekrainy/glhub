package com.geekrainy.glhub.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Domain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geekrainy.glhub.App
import com.geekrainy.glhub.Repo
import com.geekrainy.glhub.data.Forum
import coil.compose.AsyncImage

@Composable
fun rememberRepo(): Repo = (LocalContext.current.applicationContext as App).repo

/**
 * 次级文字颜色（作者名下面的时间、数据统计等）。
 * 不要直接用 colorScheme.outline 当文字色——它是给描边用的浅灰，白底上对比度只有 2:1 左右，
 * 小字看起来发虚；这里用 onSurfaceVariant 压一点透明度，既弱于正文又不糊。
 */
@Composable
fun metaColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.94f)

/**
 * 底栏占掉的高度（含系统手势条）。列表用它做底部留白，
 * 保证最后一项可以完整滚到底栏上方。
 */
val LocalBottomBarSpace = staticCompositionLocalOf { 0.dp }

/**
 * 顶栏占掉的高度（含状态栏、分隔线）**加上顶栏与内容之间的标准间距**（[GlhubSpace.topGap]）。
 * 列表把它加进 contentPadding 的 top，首项不会被顶栏挡住、也不会紧贴顶栏底边，
 * 而滚动时又能钻到半透明顶栏下面。
 */
val LocalTopBarSpace = staticCompositionLocalOf { 0.dp }

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

@Composable
fun HLine(startIndent: Dp = 0.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(with(androidx.compose.ui.platform.LocalDensity.current) { 1.toDp() })
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
fun ForumIcon(forum: Forum, size: Int = 38) {
    if (!forum.icon.isNullOrBlank()) {
        AsyncImage(
            model = forum.icon,
            contentDescription = forum.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.84f))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Domain,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size((size * 0.55).dp)
            )
        }
    }
}

/**
 * 分页条：上一页 / 页码 / 下一页。
 * 传入 [onJump] 时中间的页码变成可点的「跳页」入口，并多出 [onLast] 的「末页」快捷键。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun Pager(
    current: Int,
    total: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onJump: (() -> Unit)? = null,
    onLast: (() -> Unit)? = null,
) {
    if (total <= 1) return
    val shape = RoundedCornerShape(GlhubSpace.cardRadius)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().softCardShadow(shape)
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            PageAction("上一页", enabled = current > 1, onClick = onPrev)

            val jumpable = onJump != null
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .then(if (jumpable) Modifier.clickable(onClick = onJump!!) else Modifier)
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$current / $total",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (jumpable) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
                if (jumpable) {
                    Spacer(Modifier.width(1.dp))
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = "跳转到指定页",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            PageAction("下一页", enabled = current < total, onClick = onNext)

            if (onLast != null) {
                PageAction("末页", enabled = current < total, onClick = onLast)
            }
        }
    }
}

/** 分页条上的一个小按钮，禁用时变灰 */
@Composable
private fun PageAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = GlhubText.secondary,
        fontWeight = if (enabled) FontWeight.Medium else FontWeight.Normal,
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    )
}

/** 跳页弹窗：输页码，或用「首页 / 末页」一步到位 */
@Composable
fun JumpPageDialog(
    current: Int,
    total: Int,
    onDismiss: () -> Unit,
    onGo: (Int) -> Unit,
) {
    var text by remember { mutableStateOf(current.toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in 1..total

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("跳到指定页", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    "共 $total 页，当前第 $current 页",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { s -> text = s.filter { it.isDigit() }.take(5) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("页码", fontSize = 12.sp) },
                    placeholder = { Text("1 – $total", fontSize = 13.sp) },
                    isError = text.isNotEmpty() && !valid,
                    textStyle = TextStyle(fontSize = 15.sp),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (valid) onGo(parsed!!) }
                    ),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickChip("首页", enabled = current != 1) { onGo(1) }
                    QuickChip("末页", enabled = current != total) { onGo(total) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (valid) onGo(parsed!!) else onDismiss() }, enabled = valid) {
                Text("跳转")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun QuickChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            fontSize = 12.sp,
            color = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.outline
        )
    }
}

fun android.content.Context.openUrl(url: String) {
    runCatching {
        startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
