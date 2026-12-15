package com.example.pooltracker

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A getting-started tip at the top of the home screen (see [nextTip]): what to
 * try, "Got it" to move on, and "Hide tips" to put them all away. The widget tip
 * gets an "Add widget" button when the launcher can add one from the app.
 */
@Composable
fun TipCard(
    tip: Tip,
    canPinWidget: Boolean,
    onAddWidget: () -> Unit,
    onGotIt: () -> Unit,
    onHideAll: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariant),
        border = BorderStroke(1.dp, ChalkBlue.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tip.position().uppercase(),
                    color = ChalkBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onGotIt) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.dismiss_tip), tint = OnSurfaceMuted, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.padding(end = 12.dp)) {
                Text(
                    tip.title,
                    color = CueCream,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(tip.text(canPinWidget), color = OnSurfaceMuted, fontSize = 14.sp, lineHeight = 20.sp)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onHideAll) { Text(stringResource(R.string.hide_tips), color = OnSurfaceMuted) }
                Spacer(modifier = Modifier.width(4.dp))
                if (tip == Tip.WIDGET && canPinWidget) {
                    Button(
                        onClick = onAddWidget,
                        colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
                    ) { Text(stringResource(R.string.add_widget), fontWeight = FontWeight.Bold) }
                } else {
                    TextButton(onClick = onGotIt) { Text(stringResource(R.string.action_got_it), color = BrassLight, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
