package ch.max.exampdfsearch.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ch.max.exampdfsearch.resources.Res
import ch.max.exampdfsearch.resources.atkinson_hyperlegible_bold
import ch.max.exampdfsearch.resources.atkinson_hyperlegible_regular
import org.jetbrains.compose.resources.Font

/** Atkinson Hyperlegible, packed inside the app (U2). Compose resources load fonts in a composable. */
val AppFont: FontFamily
    @Composable get() = FontFamily(
        Font(Res.font.atkinson_hyperlegible_regular, FontWeight.Normal),
        Font(Res.font.atkinson_hyperlegible_bold, FontWeight.Bold),
    )

/** Sizes from the design: body 16, small 15, note 14, section title 20, bar title 20 bold. */
object AppText {
    val body: TextStyle @Composable get() = TextStyle(fontFamily = AppFont, fontSize = 16.sp, lineHeight = 22.4.sp)
    val bodyBold: TextStyle @Composable get() = body.copy(fontWeight = FontWeight.Bold)
    val small: TextStyle @Composable get() = body.copy(fontSize = 15.sp, lineHeight = 21.sp)
    val note: TextStyle @Composable get() = body.copy(fontSize = 14.sp, lineHeight = 19.6.sp)
    val title: TextStyle @Composable get() = body.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    val searchField: TextStyle @Composable get() = body.copy(fontSize = 18.sp, lineHeight = 25.2.sp)
}
