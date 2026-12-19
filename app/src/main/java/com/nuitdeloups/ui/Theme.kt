package com.nuitdeloups.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuitdeloups.engine.Camp
import com.nuitdeloups.engine.Role

private val Parchment = Color(0xFFF2EAD3)

private val nightColors = darkColorScheme(
    primary = Color(0xFFF1D98C), onPrimary = Color(0xFF1A1206),
    background = Color(0xFF0D1230), onBackground = Parchment,
    surface = Color(0xFF171C40), onSurface = Parchment, surfaceContainerHigh = Color(0xFF171C40),
    onSurfaceVariant = Color(0xFFC9C3DA), outline = Color(0xFF8D86A8), error = Color(0xFFFF8A7A),
)
private val dayColors = nightColors.copy(
    primary = Color(0xFFFFCB72), background = Color(0xFF3A1F2E),
    surface = Color(0xFF3A2032), surfaceContainerHigh = Color(0xFF3A2032),
)

@Composable
fun NightTheme(day: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (day) dayColors else nightColors, content = content)

fun campColor(camp: Camp) = when (camp) {
    Camp.VILLAGE -> Color(0xFF4F9DA6)
    Camp.LOUPS -> Color(0xFFC0392B)
    Camp.SOLITAIRE -> Color(0xFF8E5BC0)
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: Int = 30) = Text(
    text, modifier, color = MaterialTheme.colorScheme.primary,
    style = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.2f).sp),
)

/** Panneau translucide à liseré doré, posé sur le décor. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    edge: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .border(1.dp, edge, shape).padding(14.dp),
        content = content,
    )
}

@Composable
fun BigButton(text: String, enabled: Boolean = true, secondary: Boolean = false, onClick: () -> Unit) {
    val gold = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    val fill = if (secondary) Brush.verticalGradient(listOf(Color(0xCC1C2148), Color(0xCC11152F)))
    else Brush.verticalGradient(listOf(gold, Color(0xFFC99A45)))
    Box(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)
            .shadow(if (secondary) 0.dp else 8.dp, shape).clip(shape).background(fill)
            .border(BorderStroke(1.dp, if (secondary) gold.copy(alpha = 0.6f) else Color(0x66FFFFFF)), shape)
            .clickable(enabled, onClick = onClick)
            .heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Alignment.Center,
    ) {
        Text(
            text, color = if (secondary) gold else MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.Center,
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp,
        )
    }
}

/** Médaillon rond : emoji d'un rôle ou numéro d'une place. */
@Composable
fun Medallion(text: String, color: Color, size: Int = 42) {
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0.2f))))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape),
        Alignment.Center,
    ) { Text(text, fontSize = (size * 0.48f).sp, color = Parchment) }
}

private val cardShape = RoundedCornerShape(22.dp)

/** Carte à jouer : dos tant que [role] est nul, face après retournement. */
@Composable
fun RoleCard(role: Role?, modifier: Modifier = Modifier) {
    val angle by animateFloatAsState(if (role == null) 0f else 180f, tween(550), label = "retournement")
    // Au retour, la face est retirée aussitôt pour ne pas montrer la carte au joueur suivant.
    val face = role != null && angle > 90f
    Box(
        modifier.graphicsLayer {
            rotationY = if (role == null) 0f else angle
            cameraDistance = 14f * density
        }.shadow(16.dp, cardShape).clip(cardShape),
    ) {
        if (face && role != null) CardFace(role, Modifier.graphicsLayer { rotationY = 180f })
        else CardBack()
    }
}

@Composable
private fun CardBack() {
    val gold = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2152), Color(0xFF080A1C))))) {
        val r = size.width * 0.3f
        val center = Offset(size.width / 2, size.height * 0.45f)
        drawCircle(Brush.radialGradient(listOf(Color(0x66F6E7B0), Color.Transparent), center, r * 1.8f), r * 1.8f, center)
        drawCircle(Color(0xFFEFDC9A), r, center)
        wolf(Offset(center.x - r * 0.72f, center.y - r * 0.68f), r * 1.45f, Color(0xFF0B0E26))
        val inset = 12.dp.toPx()
        drawRoundRect(
            gold.copy(alpha = 0.7f), Offset(inset, inset),
            androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset),
            androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
            androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
        )
    }
}

@Composable
private fun CardFace(role: Role, modifier: Modifier) {
    val color = campColor(role.camp)
    Column(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.9f), Color(0xFF12142E), Color(0xFF0A0B1C))))
            .padding(12.dp)
            .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(14.dp)
            .verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(150.dp).background(Brush.radialGradient(listOf(Color(0xCCF6E7B0), Color.Transparent)), CircleShape),
            Alignment.Center,
        ) { Text(role.icon, fontSize = 72.sp) }
        Title(role.label, size = 26)
        Text("Camp : ${role.camp.label}", color = Parchment, fontWeight = FontWeight.Bold)
        Text(role.description, color = Parchment, textAlign = TextAlign.Center, fontSize = 16.sp)
    }
}
