package com.geekrainy.glhub.ui

import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.geekrainy.glhub.data.ImageSaver
import com.geekrainy.glhub.data.Seg
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全站统一的字号层级。原先各处散着 10.5 / 11 / 11.5 / 12 / 12.5 / 13 / 14.5 / 15 / 17 / 18 / 19sp，
 * 同一层级在不同页面差半号，扫起来很乱；这里收敛成五档，页面只引用这里的值。
 */
object GlhubText {
    /** 顶栏标题 */
    val bar = 18.sp
    /** 顶栏副标题、卡片分组标题 */
    val sub = 12.sp
    /** 列表标题、帖子标题 */
    val title = 16.sp
    /** 正文 */
    val body = 16.sp
    /** 正文行高：1.65 倍左右，长文读起来不挤 */
    val bodyLine = 26.sp
    /** 次要信息：预览、作者名 */
    val secondary = 13.sp
    /** 元信息：楼层、时间、浏览数 */
    val meta = 12.sp
    /** 标签、胶囊 */
    val tag = 11.sp
}

/** 全站统一的间距：页面左右 16dp，卡片之间 10dp，卡片内 14dp，顶栏与内容之间 12dp */
object GlhubSpace {
    val page = 16.dp
    val gap = 10.dp
    val card = 14.dp
    val cardRadius = 16.dp

    /**
     * 顶栏底边到第一项内容之间的间距。
     * 顶栏是浮在内容上的模糊层，如果内容紧贴分隔线起步，滚动前后都分不清「内容从哪开始」，
     * 视觉上像被顶栏压着；留 12dp（和卡片之间的 10dp 同一量级）后首项有呼吸感。
     */
    val topGap = 12.dp
}

/**
 * 全站统一的顶部栏。
 *
 * 顶栏是**浮在内容之上的半透明模糊层**，而不是一块不透明的色带：
 * 1. 背景从屏幕最顶端（状态栏）开始铺，和状态栏连成一片，不存在「状态栏一条、顶栏一条」的割裂；
 * 2. 列表内容从顶栏下方滚过并被高斯模糊（Android 12+ 用 RenderEffect，低版本自动降级为半透明遮罩）；
 * 3. 标题与按钮仍在 safeDrawing 之下，不会被前置摄像头/挖孔挡住；
 * 4. 底边只有一条很淡的分隔线，滚动时内容从下面浮现出来。
 *
 * 注意：不要给 hazeEffect 传 mask（Brush）或 fallbackTint——带这两个参数它会退回不带模糊的降级实现。
 */
@Composable
fun GlhubTopBar(
    title: String,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    hazeState: HazeState,
) {
    val bg = MaterialTheme.colorScheme.background
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .hazeEffect(hazeState) {
                blurEnabled = true
                style = HazeStyle(
                    backgroundColor = bg.copy(alpha = 0.50f),
                    tints = listOf(HazeTint(bg.copy(alpha = 0.26f))),
                    blurRadius = 22.dp,
                    noiseFactor = 0.02f,
                )
            }
            // 再垫一层很淡的底色：没有 RenderEffect 的设备上全靠它保证文字可读
            .background(bg.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .height(TopBarHeight)
                .padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            navigationIcon?.invoke()
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = if (navigationIcon == null) 12.dp else 2.dp, end = 4.dp)
            ) {
                Text(
                    title,
                    fontSize = GlhubText.bar,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        modifier = Modifier.padding(top = 1.dp),
                        fontSize = GlhubText.sub,
                        lineHeight = 15.sp,
                        color = metaColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(TopBarDivider)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        )
    }
}

/** 顶栏内容区高度（不含状态栏） */
private val TopBarHeight
    @Composable get() = with(LocalDensity.current) {
        maxOf(52.dp, 22.sp.toDp() + 15.sp.toDp() + 12.dp)
    }

/** 顶栏底边的分隔线 */
private val TopBarDivider = 1.dp

/**
 * 页面骨架：模糊顶栏 + 内容。内容整体作为模糊源，顶栏浮在上面。
 *
 * 内容区通过 [LocalTopBarSpace] 拿到顶栏占掉的高度 + 与顶栏之间的标准间距，列表把它加进
 * contentPadding 的 top，首项不会被顶栏挡住、也不会紧贴顶栏底边，滚动时又能钻到顶栏下面去。
 */
@Composable
fun GlhubScaffold(
    title: String,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable BoxScope.() -> Unit,
) {
    val hazeState = rememberHazeState()
    val density = LocalDensity.current
    val topSpace = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() } +
        TopBarHeight + TopBarDivider + GlhubSpace.topGap
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }

    Box(Modifier.fillMaxSize().background(containerColor)) {
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            CompositionLocalProvider(LocalTopBarSpace provides topSpace) {
                content()
            }
        }
        GlhubTopBar(
            title = title,
            subtitle = subtitle,
            navigationIcon = navigationIcon,
            actions = actions,
            hazeState = hazeState,
        )
        if (floatingActionButton != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp + navBottom)
            ) { floatingActionButton() }
        }
    }
}

/**
 * 全站统一的柔和投影。
 *
 * Material 默认的 `shadowElevation = 1.dp` 投影在亮色主题下边缘很硬——模糊半径小、浓度高，
 * 看起来像卡片外面套了一圈细描边，而不是「浮起来一点」。这里把 elevation 调大（加大模糊半径），
 * 同时把 ambient/spot 颜色压到很低的不透明度（降低浓度）：结果是向外晕开的一圈淡影，没有硬边。
 *
 * 颜色固定用黑色而不是 onSurface：深色主题下 onSurface 接近白色，投影会变成一圈发白的「光晕」。
 */
@Composable
fun Modifier.softCardShadow(shape: Shape): Modifier {
    val shadowColor = Color.Black.copy(alpha = 0.09f)
    return this.shadow(
        elevation = 4.dp,
        shape = shape,
        clip = false,
        ambientColor = shadowColor,
        spotColor = shadowColor,
    )
}

/**
 * 带顶栏避让的下拉刷新容器。
 *
 * Material3 的 `PullToRefreshBox` 默认把指示器贴在内容区顶端，而我们的顶栏是浮在内容之上的
 * 模糊层（内容从状态栏下方就开始铺），于是下拉出来的转圈会被顶栏整块盖住。
 * 这里把指示器下移到顶栏下沿（[LocalTopBarSpace]），下拉时才能看见。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlhubPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = LocalTopBarSpace.current),
                containerColor = MaterialTheme.colorScheme.surface,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        content = content,
    )
}

/**
 * 全站统一的卡片：16dp 圆角 + 柔和投影，不描边。
 * 之前各页面的卡片有 14/16 两种圆角、有的带描边有的不带，这里收敛成一种。
 */
@Composable
fun GlhubCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(GlhubSpace.card),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(GlhubSpace.cardRadius)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        // 投影交给 softCardShadow，这里关掉 Material 自带的那层，避免两套阴影叠加
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .softCardShadow(shape)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

/** 卡片里的分组小标题 */
@Composable
fun SectionTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            fontSize = GlhubText.sub,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * [dense] 为 true 时用更小的字号和更扁的内边距——「置顶 / 精华」这类穿插在元信息行里的小角标用它，
 * 免得把一行文字的高度撑起来。
 */
@Composable
fun Tag(text: String, color: Color, filled: Boolean = false, dense: Boolean = false) {
    val bg = if (filled) color else color.copy(alpha = 0.12f)
    val fg = if (filled) Color.White else color
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(if (dense) 5.dp else 8.dp))
            .background(bg)
            .padding(
                horizontal = if (dense) 4.dp else 6.dp,
                vertical = if (dense) 1.dp else 2.dp
            )
    ) {
        Text(
            text,
            color = fg,
            fontSize = if (dense) 11.sp else GlhubText.tag,
            lineHeight = if (dense) 15.sp else 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** 「置顶 / 精华 / 已读」角标配色：置顶最扎眼，精华次之，已读最弱 */
@Composable
fun badgeTint(text: String): Color = when {
    text.contains("置顶") -> MaterialTheme.colorScheme.error
    text.contains("精华") -> MaterialTheme.colorScheme.tertiary
    text.contains("已读") -> MaterialTheme.colorScheme.outline
    else -> MaterialTheme.colorScheme.secondary
}

/** 元信息里「图标 + 数量」：眼睛=浏览，气泡=回复，比文字更省地方也更好扫 */
@Composable
private fun MetaCount(icon: ImageVector, count: String) {
    val tint = metaColor()
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
    Spacer(Modifier.width(3.dp))
    Text(count, fontSize = GlhubText.meta, color = tint, maxLines = 1, softWrap = false)
}

/**
 * 帖子元信息行：「置顶 / 精华」小角标 → 作者 → 浏览 → 回复 → `+N`（本次进入后的新回复）。
 *
 * 板块列表和帖子详情头部共用这一个实现——两处样式必须完全一致，
 * 所以角标位置、作者名主色调、圆点分隔、图标大小都在这里收口。
 */
@Composable
fun ThreadMetaLine(
    author: String?,
    views: String?,
    replies: String?,
    modifier: Modifier = Modifier,
    badges: List<String> = emptyList(),
    newCount: Int = 0,
) {
    val tint = metaColor()
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        // 角标放在作者前面：先看到「这是置顶/精华」，再看是谁发的
        if (badges.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                badges.forEach { Tag(it, badgeTint(it), dense = true) }
            }
            Spacer(Modifier.width(5.dp))
        }
        if (!author.isNullOrBlank()) {
            Text(
                author,
                fontSize = GlhubText.meta,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text("  ·  ", fontSize = GlhubText.meta, color = tint)
        }
        if (views.isNullOrBlank() && replies.isNullOrBlank()) {
            Spacer(Modifier.width(2.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!views.isNullOrBlank()) {
                    MetaCount(Icons.Outlined.Visibility, views)
                    Text("  ·  ", fontSize = GlhubText.meta, color = tint)
                }
                MetaCount(Icons.AutoMirrored.Outlined.Chat, replies ?: "0")
            }
        }
        // 新回复只给一个高亮的 +N，不复述「新回复 N 条」那串字
        if (newCount > 0) {
            Spacer(Modifier.width(3.dp))
            Text(
                "+$newCount",
                fontSize = GlhubText.meta,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun LoadingBox(text: String = "正在加载…") {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 88.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(14.dp))
        Text(text, fontSize = GlhubText.secondary, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AppendError(message: String, onRetry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("加载下一页失败：$message", Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
            fontSize = GlhubText.secondary)
        androidx.compose.material3.TextButton(onClick = onRetry) { Text("重试") }
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(44.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            message,
            fontSize = GlhubText.secondary,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(12.dp)) { Text("重试") }
        }
    }
}

@Composable
fun EmptyBox(
    text: String,
    hint: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Outlined.Inbox,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(44.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                hint,
                fontSize = GlhubText.meta,
                lineHeight = 18.sp,
                color = metaColor(),
                textAlign = TextAlign.Center
            )
        }
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}

@Composable
fun Avatar(url: String?, name: String, size: Int = 36) {
    val bg = MaterialTheme.colorScheme.primaryContainer
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (url.isNullOrBlank()) {
            Text(
                name.take(1),
                fontSize = (size / 2.4).sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size.dp)
            )
        }
    }
}

private sealed interface BodyBlock {
    /** 连续的文本/链接合成一段，链接才能在行内跟文字排在一起 */
    data class Inline(val parts: List<Seg>) : BodyBlock
    data class Quote(val text: String) : BodyBlock
    data class Image(val url: String) : BodyBlock
}

private fun bodyBlocks(segments: List<Seg>): List<BodyBlock> {
    val out = mutableListOf<BodyBlock>()
    val inline = mutableListOf<Seg>()
    fun flush() {
        if (inline.isNotEmpty()) {
            out += BodyBlock.Inline(inline.toList())
            inline.clear()
        }
    }
    segments.forEach { seg ->
        when (seg) {
            is Seg.Text, is Seg.Link -> inline += seg
            is Seg.Quote -> { flush(); out += BodyBlock.Quote(seg.text) }
            is Seg.Image -> { flush(); out += BodyBlock.Image(seg.url) }
        }
    }
    flush()
    return out
}

private const val LinkIconId = "link_open"

/**
 * 一段正文里的文字 + 链接：链接用主题色下划线，并在结尾跟一个 14sp 的「打开」小图标。
 * 图标和文字共用同一段 LinkAnnotation，所以点图标也能打开链接。
 */
@Composable
private fun LinkifiedParagraph(
    parts: List<Seg>,
    onLinkClick: (Seg.Link) -> Unit,
) {
    val links = mutableListOf<Seg.Link>()
    val annotated = buildAnnotatedString {
        parts.forEach { part ->
            when (part) {
                is Seg.Text -> append(part.text)
                is Seg.Link -> {
                    val index = links.size
                    links += part
                    val start = length
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                        )
                    ) { append(part.text) }
                    appendInlineContent(LinkIconId, "↗")
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = "link-$index",
                            linkInteractionListener = { links.getOrNull(index)?.let(onLinkClick) },
                        ),
                        start,
                        length,
                    )
                }
                else -> {}
            }
        }
    }
    val iconColor = MaterialTheme.colorScheme.primary
    val inlineContent = remember(iconColor) {
        mapOf(
            LinkIconId to InlineTextContent(
                Placeholder(14.sp, 14.sp, PlaceholderVerticalAlign.TextCenter)
            ) {
                Icon(
                    Icons.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(12.dp),
                )
            }
        )
    }
    BasicText(
        text = annotated,
        style = TextStyle(
            fontSize = GlhubText.body,
            lineHeight = GlhubText.bodyLine,
            color = MaterialTheme.colorScheme.onSurface,
        ),
        inlineContent = inlineContent,
    )
}

/**
 * 帖子正文渲染：文本段落 + 图片 + 引用块 + 链接。
 * 阅读舒适度优先：正文 15sp / 25sp 行高，段间 10dp，引用块缩进并降低对比，图片圆角 12dp。
 *
 * [onImageClick] 传入时图片可点（点开全屏看图）；[onLinkClick] 由上层决定站内帖子走内部导航、
 * 外站链接调用浏览器。
 */
@Composable
fun PostBody(
    segments: List<Seg>,
    modifier: Modifier = Modifier,
    onImageClick: (String) -> Unit = {},
    onLinkClick: (Seg.Link) -> Unit = {},
) {
    val blocks = remember(segments) { bodyBlocks(segments) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is BodyBlock.Inline -> LinkifiedParagraph(block.parts, onLinkClick)

                is BodyBlock.Quote -> Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(vertical = 10.dp)) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .heightIn(min = 36.dp)
                                .background(MaterialTheme.colorScheme.outline)
                        )
                        Text(
                            block.text,
                            modifier = Modifier.padding(horizontal = 12.dp),
                            fontSize = GlhubText.secondary,
                            lineHeight = 21.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 12,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                is BodyBlock.Image -> {
                    val ctx = LocalContext.current
                    // 加载失败后点一下重试：换一个新的内存缓存 key，让 Coil 重新发请求
                    //（失败结果不会被缓存，但同一个 model 不会重新请求，必须让 model 变化）
                    var retry by remember(block.url) { mutableIntStateOf(0) }
                    val request = remember(block.url, retry) {
                        ImageRequest.Builder(ctx)
                            .data(block.url)
                            .crossfade(true)
                            .memoryCacheKey(if (retry == 0) null else "${block.url}#retry$retry")
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onImageClick(block.url) },
                        // 加载中给一块闪动骨架，而不是一片空白（论坛图片通常几百 KB，弱网下要等好几秒）
                        loading = { ImageSkeleton(Modifier.fillMaxWidth().height(180.dp)) },
                        error = { ImageFailedBox(onRetry = { retry++ }) },
                        success = { SubcomposeAsyncImageContent() },
                    )
                }
            }
        }
    }
}

/** 图片加载中的骨架：一条来回扫的高光，尺寸与图片占位一致，避免「图来了才撑开」的跳动 */
@Composable
fun ImageSkeleton(modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surface
    val transition = rememberInfiniteTransition(label = "skeleton")
    val shift by transition.animateFloat(
        initialValue = -500f,
        targetValue = 1500f,
        animationSpec = infiniteRepeatable(animation = tween(1300, easing = LinearEasing)),
        label = "skeleton-shift",
    )
    Box(
        modifier.background(
            Brush.horizontalGradient(
                colors = listOf(base, highlight, base),
                startX = shift,
                endX = shift + 500f,
            )
        )
    )
}

/** 图片加载失败（403、图挂了、游客看不了）时的占位，点一下重新加载 */
@Composable
private fun ImageFailedBox(onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onRetry),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "图片加载失败",
                fontSize = GlhubText.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "点击重试",
                fontSize = GlhubText.tag,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * 全屏看图：双指缩放、双击放大/还原、放大后可拖动；右上角关闭（返回键同样关闭）。
 *
 * 用 Dialog + usePlatformDefaultWidth=false 铺满全屏，背景压到近黑，避免状态栏/导航栏的浅色干扰。
 */
@Composable
fun ImageViewerDialog(url: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val repo = rememberRepo()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var showSpinner by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val model = remember(url) { ImageRequest.Builder(ctx).data(url).crossfade(true).build() }
    val painter = rememberAsyncImagePainter(model)
    // 图片已经画出来了，说明原图就在 Coil 的磁盘缓存里；拿这个 key 就能直接读字节，不用再下一次
    val diskKey = (painter.state as? AsyncImagePainter.State.Success)?.result?.diskCacheKey

    // 读缓存写相册通常几十毫秒，转圈闪一下反而更晃眼：超过 200ms 才显示进度
    LaunchedEffect(saving) {
        if (saving) {
            delay(200)
            if (saving) showSpinner = true
        } else {
            showSpinner = false
        }
    }

    fun doSave() {
        if (saving) return
        saving = true
        scope.launch {
            val result = runCatching { ImageSaver.save(ctx, repo.http.client, url, diskKey) }
            saving = false
            result.onSuccess {
                saved = true
                ctx.toast("已保存到相册：$it")
            }.onFailure {
                ctx.toast(it.message ?: "保存失败")
            }
        }
    }

    // Android 9 及以下写公共相册需要存储权限，点了按钮再申请，不提前要
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) doSave() else ctx.toast("没有存储权限，无法保存图片")
    }

    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val next = (scale * zoomChange).coerceIn(1f, 5f)
        scale = next
        val limitX = viewport.width * (next - 1f) / 2
        val limitY = viewport.height * (next - 1f) / 2
        val moved = offset + panChange
        offset = Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            Image(
                painter = painter,
                contentDescription = "帖子图片，双击缩放",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged {
                        viewport = it
                        offset = Offset.Zero
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .transformable(transformState)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    },
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val needsPermission = Build.VERSION.SDK_INT <= 28 &&
                            ContextCompat.checkSelfPermission(
                                ctx, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsPermission) {
                            permissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            doSave()
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape)
                ) {
                    when {
                        showSpinner -> CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                            color = Color.White
                        )
                        else -> Icon(
                            if (saved) Icons.Filled.DownloadDone else Icons.Outlined.Download,
                            contentDescription = "保存到相册",
                            tint = Color.White
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
                }
            }
            Text(
                "双指缩放 · 双击放大 · 右上角可保存",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp),
                fontSize = GlhubText.meta,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}
