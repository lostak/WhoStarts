package com.example.pooltracker

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/**
 * The night's recap at the top of the home screen, once the Tonight card has
 * gone (see [nightRecap]): when it was and how long, the MVP and their record,
 * the best run, the races and everyone's won–lost. Tapping the summary (or
 * Standings) opens that session's leaderboard; Share sends it to the group
 * chat; the × closes it for good.
 */
@Composable
fun RecapCard(
    recap: NightRecap,
    now: Long,
    zone: ZoneId,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    badges: String? = null
) {
    val context = LocalContext.current
    val session = recap.session
    val title = session.recapTitle(now, zone)
    val badgesLabel = stringResource(R.string.new_badges)
    val spoken = remember(recap, title, badges) {
        recap.spokenSummary(now, zone) + (badges?.let { ". $badgesLabel: $it" } ?: "")
    }
    val mvpKeys = recap.mvps.map { playerKey(it.name) }.toSet()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = FeltGreenDark),
        border = BorderStroke(1.dp, Brass.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardHeading(
                    stringResource(if (recap.gameNight) R.string.game_night_recap_heading else R.string.recap_heading, title),
                    session.gamesAndLength(),
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close_recap), tint = OnSurfaceMuted, modifier = Modifier.size(20.dp))
                }
            }

            // The summary: one button for TalkBack that reads the whole night.
            val openLabel = stringResource(R.string.open_standings_for, title.lowercase())
            Column(
                modifier = Modifier
                    .padding(end = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpen)
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        role = Role.Button
                        onClick(label = openLabel) { onOpen(); true }
                    }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (recap.mvps.isEmpty()) SurfaceVariant else Brass),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = if (recap.mvps.isEmpty()) OnSurfaceMuted else OnBrass,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val name = recap.mvpName()
                        if (name != null) {
                            Text(stringResource(R.string.mvp), color = BrassLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text(name, color = CueCream, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            recap.mvpStat()?.let { Text(it, color = BrassLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        } else {
                            Text(
                                recap.noMvpLine() ?: session.headline(),
                                color = CueCream,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
                        }
                    }
                }
                recap.bestRunLine()?.let { line ->
                    Spacer(modifier = Modifier.height(10.dp))
                    RecapFact(label = stringResource(R.string.best_run), value = line)
                }
                session.raceLine()?.let { line ->
                    Spacer(modifier = Modifier.height(4.dp))
                    RecapFact(label = stringResource(R.string.races), value = line)
                }
                session.finishesLine()?.let { line ->
                    Spacer(modifier = Modifier.height(4.dp))
                    RecapFact(label = stringResource(R.string.finishes), value = line)
                }
                // Badges earned that night: "Ann: MVP and Hat trick · Bo: Spoiler".
                badges?.let { line ->
                    Spacer(modifier = Modifier.height(4.dp))
                    RecapFact(label = badgesLabel, value = line)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.standings.forEach { s ->
                        val mvp = playerKey(s.name) in mvpKeys
                        Text(
                            s.sessionChip(),
                            color = if (mvp) OnBrass else CueCream,
                            fontSize = 13.sp,
                            fontWeight = if (mvp) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (mvp) Brass else SurfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val shareTitle = stringResource(R.string.share_recap_title)
                TextButton(onClick = { context.openShareSheet(recap.shareText(now, zone, badges), shareTitle) }) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = BrassLight, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share), color = BrassLight, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onOpen) {
                    Text(stringResource(R.string.standings), color = BrassLight, fontWeight = FontWeight.SemiBold)
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = BrassLight,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Dark text on the brass MVP badge and chip. */

/** "Best run   Ann · 4 in a row" */
@Composable
private fun RecapFact(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = OnSurfaceMuted, fontSize = 12.sp, modifier = Modifier.widthIn(min = 72.dp).padding(end = 8.dp))
        Text(value, color = CueCream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
