package ua.play.tv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import ua.play.tv.domain.Images
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.sz

/**
 * Клікабельний елемент, що однаково працює і з пультом, і з дотиком:
 * у фокусі (D-pad) отримує бірюзову рамку та легке збільшення,
 * OK/Enter на пульті і тап на екрані викликають onClick.
 */
fun Modifier.uaClickable(
    shape: Shape = RoundedCornerShape(12.dp),
    focusScale: Float = 1.04f,
    ringWidth: Dp = 3.dp,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "focusScale")
    this
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (pressed) 0.85f else 1f
        }
        .then(if (focused) Modifier.border(ringWidth, UaColors.Accent, shape) else Modifier)
        .clip(shape)
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/** Градієнт-заглушка, поки (або якщо) постер не завантажився. Колір залежить від назви. */
fun placeholderBrush(seed: String): Brush {
    val h = ((seed.hashCode() and 0x7fffffff) % 360).toFloat()
    return Brush.linearGradient(
        listOf(Color.hsl(h, 0.55f, 0.20f), Color.hsl((h + 40f) % 360f, 0.65f, 0.45f)),
    )
}

@Composable
fun RatingBadge(rating: Double, modifier: Modifier = Modifier) {
    if (rating <= 0.0) return
    Row(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(UaColors.Bg.copy(alpha = 0.78f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Icons.Rounded.Star, null, tint = UaColors.Star, modifier = Modifier.size(sz(13f)))
        Text(String.format("%.1f", rating), color = UaColors.Text, fontSize = fs(12f), fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PosterCard(
    item: MediaItem,
    width: Dp = Dp.Unspecified,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    Column(
        modifier.then(if (width != Dp.Unspecified) Modifier.width(width) else Modifier.fillMaxWidth()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .uaClickable(RoundedCornerShape(14.dp), focusRequester = focusRequester, onClick = onClick)
                .background(placeholderBrush(item.title)),
        ) {
            AsyncImage(
                model = Images.poster(item.posterPath),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to UaColors.Bg.copy(alpha = 0.85f))),
            )
            RatingBadge(item.rating, Modifier.align(Alignment.TopStart).padding(8.dp))
            if (item.type == MediaType.TV) {
                Text(
                    "Серіал",
                    color = UaColors.OnAccent,
                    fontSize = fs(10f),
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(UaColors.Accent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            item.title,
            color = UaColors.Text,
            fontSize = fs(14f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            item.meta,
            color = UaColors.TextDim,
            fontSize = fs(12f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Широка картка (кадр з серії, «Продовжити»): зображення, прогрес і підписи. */
@Composable
fun LandscapeCard(
    imageUrl: String?,
    seed: String,
    title: String,
    subtitle: String,
    width: Dp = Dp.Unspecified,
    progress: Float? = null,
    focusRequester: FocusRequester? = null,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        Modifier.then(if (width != Dp.Unspecified) Modifier.width(width) else Modifier.fillMaxWidth()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .uaClickable(RoundedCornerShape(12.dp), focusRequester = focusRequester, onClick = onClick)
                .background(placeholderBrush(seed))
                .then(if (highlight) Modifier.border(2.dp, UaColors.Accent, RoundedCornerShape(12.dp)) else Modifier),
        ) {
            AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (progress != null && progress > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(Color.White.copy(alpha = 0.3f)),
                ) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(5.dp).background(UaColors.Accent))
                }
            }
        }
        Text(title, color = UaColors.Text, fontSize = fs(14f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = UaColors.TextDim, fontSize = fs(12f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun UaChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Text(
        text,
        color = if (selected) UaColors.OnAccent else UaColors.Text,
        fontSize = fs(14f),
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .uaClickable(CircleShape, focusScale = 1.06f, onClick = onClick)
            .background(if (selected) UaColors.Accent else UaColors.Surface)
            .padding(horizontal = sz(16f), vertical = sz(8f)),
    )
}

@Composable
fun IconTextButton(
    icon: ImageVector,
    label: String?,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val bg = if (primary) UaColors.Accent else UaColors.SurfaceHi
    val fg = if (primary) UaColors.OnAccent else UaColors.Text
    Row(
        modifier
            .uaClickable(RoundedCornerShape(14.dp), focusRequester = focusRequester, onClick = onClick)
            .background(bg)
            .defaultMinSize(minHeight = 48.dp, minWidth = 48.dp)
            .padding(horizontal = if (label == null) sz(12f) else sz(18f), vertical = sz(10f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(sz(22f)))
        if (label != null) Text(label, color = fg, fontSize = fs(15f), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SectionHeader(title: String, onMore: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = UaColors.Text, fontSize = fs(20f), fontWeight = FontWeight.Bold)
        if (onMore != null) {
            Row(
                Modifier
                    .uaClickable(CircleShape, focusScale = 1.06f, onClick = onMore)
                    .background(UaColors.Surface)
                    .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Більше", color = UaColors.Accent, fontSize = fs(13f), fontWeight = FontWeight.SemiBold)
                Icon(Icons.Rounded.ChevronRight, null, tint = UaColors.Accent, modifier = Modifier.size(sz(18f)))
            }
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = UaColors.Accent, modifier = Modifier.size(sz(32f)))
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message, color = UaColors.TextDim, fontSize = fs(14f))
        if (onRetry != null) {
            Text(
                "Спробувати ще раз",
                color = UaColors.OnAccent,
                fontSize = fs(14f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .uaClickable(CircleShape, onClick = onRetry)
                    .background(UaColors.Accent)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
fun EmptyBox(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, color = UaColors.TextDim, fontSize = fs(15f))
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
