package love.yinlin.harmony.example

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun CounterContent(counter: Counter, onDraw: (Int) -> Unit, onButtonPosition: (IntOffset) -> Unit) {
    val count by counter.count.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF101C2A)).safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText("Rachel KMP", style = TextStyle(color = Color(0xFFA5E1D9), fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
        BasicText("Native counter", style = TextStyle(color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold))
        BasicText(platformLabel(), style = TextStyle(color = Color(0xFFBAC8D7), fontSize = 14.sp))
        BasicText(
            text = count.toString(),
            modifier = Modifier.drawWithContent {
                drawContent()
                onDraw(count)
            },
            style = TextStyle(color = Color.White, fontSize = 58.sp, fontWeight = FontWeight.Bold),
        )
        Box(
            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFA5E1D9))
                .onGloballyPositioned {
                    val origin = it.positionInRoot()
                    onButtonPosition(IntOffset((origin.x + it.size.width / 2f).roundToInt(), (origin.y + it.size.height / 2f).roundToInt()))
                }
                .clickable(role = Role.Button, onClick = counter::increment).padding(horizontal = 32.dp, vertical = 16.dp),
        ) {
            BasicText("Increment", style = TextStyle(color = Color(0xFF102F31), fontSize = 18.sp, fontWeight = FontWeight.Bold))
        }
    }
}
