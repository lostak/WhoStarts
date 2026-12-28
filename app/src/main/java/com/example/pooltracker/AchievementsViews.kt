package com.example.pooltracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/** Medal colours: gold is the theme's brass; silver and bronze are fixed metals. */
private val SilverMedal = Color(0xFFB9C0C8)
private val BronzeMedal = Color(0xFFC07A45)
private val MedalInk = Color(0xFF1A1A1A)

private fun BadgeTier.medal(): Color = when (this) {
    BadgeTier.GOLD -> Brass
    BadgeTier.SILVER -> SilverMedal
    BadgeTier.BRONZE -> BronzeMedal
}

/**
 * A badge's round medal: filled in its tier's metal with a star (a trophy for
 * Champion) once earned, an outline with a lock until then.
 */
@Composable
fun BadgeMedal(badge: Badge, earned: Boolean, size: Dp = 40.dp) {
    val metal = badge.tier.medal()
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (earned) metal else Color.Transparent)
            .border(1.5.dp, if (earned) metal else OnSurfaceMuted.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            when {
                !earned -> Icons.Default.Lock
                badge == Badge.CHAMPION -> TrophyIcon
                else -> Icons.Default.Star
            },
            contentDescription = null,
            tint = if (!earned) OnSurfaceMuted else if (badge.tier == BadgeTier.GOLD) OnBrass else MedalInk,
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

/**
 * One badge in a list: medal, its name with the date earned (or "7 of 10")
 * beside it, what it takes ("Win 10 games"), and a bar that is full once it's
 * earned. Every badge row is the same
 * height ([RowSpecs.BADGE]); TalkBack reads it as one sentence.
 */
@Composable
fun BadgeRow(status: BadgeStatus, zone: ZoneId) {
    val label = remember(status) { status.statusLabel(zone) }
    val spoken = remember(status) { status.spoken(zone) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowHeight(RowSpecs.BADGE)
            .padding(vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        BadgeMedal(status.badge, status.earned)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            // The name, with the date earned (or "7 of 10") beside it; what it takes underneath.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    status.badge.title,
                    color = if (status.earned) CueCream else OnSurfaceMuted,
                    fontSize = 15.sp,
                    lineHeight = LineSp.NAME.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = lines(1),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (label != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        label,
                        color = if (status.earned) BrassLight else OnSurfaceMuted,
                        fontSize = 12.sp,
                        lineHeight = LineSp.NAME.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            Text(
                status.badge.requirement,
                color = OnSurfaceMuted,
                fontSize = 12.sp,
                lineHeight = LineSp.DETAIL.sp,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            ProgressBar(status.fraction, if (status.earned) status.badge.tier.medal() else Brass)
        }
    }
}

/** A thin 4dp bar filled to [fraction]. */
@Composable
private fun ProgressBar(fraction: Float, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(OnSurfaceMuted.copy(alpha = 0.18f))
    ) {
        if (fraction > 0f) Box(modifier = Modifier.weight(fraction).fillMaxHeight().background(color))
        if (fraction < 1f) Spacer(modifier = Modifier.weight(1f - fraction))
    }
}

@Composable
private fun AchievementsHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = OnSurfaceMuted,
        modifier = Modifier
            .padding(top = 14.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/**
 * The Achievements section of a player card: how many they've earned, their
 * latest three, the two they're closest to, and "See all achievements".
 */
@Composable
fun PlayerAchievementsSection(badges: PlayerBadges, zone: ZoneId, onOpen: () -> Unit) {
    AchievementsHeading(stringResource(R.string.achievements_heading, badges.countLabel()))
    val latest = badges.earned.take(3)
    val next = badges.nextUp(2)
    if (latest.isEmpty() && next.isEmpty()) {
        Text(stringResource(R.string.achievements_none_yet), color = OnSurfaceMuted, fontSize = 13.sp)
    }
    latest.forEach { BadgeRow(it, zone) }
    if (next.isNotEmpty()) {
        Text(
            stringResource(R.string.achievements_next_up),
            color = OnSurfaceMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        next.forEach { BadgeRow(it, zone) }
    }
    TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Default.Star, contentDescription = null, tint = BrassLight, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.achievements_see_all), color = BrassLight, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Every badge for one player: the ones they've earned (newest first) and the
 * ones still to get (closest first, with progress). Share and Copy send the
 * list as text, for some friendly trash talk in the group chat.
 */
@Composable
fun PlayerAchievementsDialog(badges: PlayerBadges, zone: ZoneId, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val earned = badges.earned
    val locked = badges.locked
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = {
            DialogTitleColumn {
                Text(
                    stringResource(R.string.achievements),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    stringResource(R.string.achievements_player_subtitle, badges.name, badges.countLabel()),
                    color = OnSurfaceMuted,
                    fontSize = 13.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(stringResource(R.string.achievements_scope), color = OnSurfaceMuted, fontSize = 12.sp)
                if (earned.isNotEmpty()) {
                    AchievementsHeading(stringResource(R.string.achievements_earned, earned.size))
                    earned.forEach { BadgeRow(it, zone) }
                }
                if (locked.isNotEmpty()) {
                    AchievementsHeading(stringResource(R.string.achievements_locked, locked.size))
                    locked.forEach { BadgeRow(it, zone) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_back), color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            val share = remember(badges) { badges.shareText(zone) }
            ShareAndCopy(
                text = share,
                clipLabel = badges.name,
                shareTitle = stringResource(R.string.share_achievements_title),
                shareDescription = stringResource(R.string.share_achievements_description, badges.name),
                copyDescription = stringResource(R.string.copy_achievements_description, badges.name),
                context = context
            )
        }
    )
}

@Composable
private fun ShareAndCopy(
    text: String,
    clipLabel: String,
    shareTitle: String,
    shareDescription: String,
    copyDescription: String,
    context: android.content.Context
) {
    val copiedMessage = stringResource(R.string.copied)
    Row {
        TextButton(
            onClick = { context.copyToClipboard(clipLabel, text, copiedMessage) },
            modifier = Modifier.semantics { contentDescription = copyDescription }
        ) {
            Icon(CopyIcon, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_copy), color = ChalkBlue)
        }
        TextButton(
            onClick = { context.openShareSheet(text, shareTitle) },
            modifier = Modifier.semantics { contentDescription = shareDescription }
        ) {
            Icon(Icons.Default.Share, contentDescription = null, tint = ChalkBlue, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_share), color = ChalkBlue)
        }
    }
}

/**
 * The trophy room (More options > Achievements): everyone who has earned a badge,
 * most first, each opening their full list, then the latest unlocks across the
 * table. Share sends the standings and latest unlocks as text.
 */
@Composable
fun AchievementsDialog(book: BadgeBook, zone: ZoneId, onOpenPlayer: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val ranking = remember(book) { book.ranking() }
    val unlocks = remember(book) { book.latestUnlocks(10) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.wideDialog().closeOnEscape(onClose = onDismiss),
        properties = wideDialogProperties(),
        containerColor = SurfaceVariant,
        tonalElevation = DialogTint,
        titleContentColor = CueCream,
        textContentColor = CueCream,
        title = {
            DialogTitleColumn {
                Text(
                    stringResource(R.string.achievements),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(stringResource(R.string.achievements_scope), color = OnSurfaceMuted, fontSize = 13.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (ranking.isEmpty()) {
                    Text(stringResource(R.string.achievements_empty), color = OnSurfaceMuted)
                } else {
                    Text(
                        stringResource(R.string.achievements_tap_hint),
                        color = OnSurfaceMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    ranking.forEach { p -> TrophyPlayerRow(p, zone, onOpen = { onOpenPlayer(p.name) }) }
                    if (unlocks.isNotEmpty()) {
                        AchievementsHeading(stringResource(R.string.achievements_latest))
                        unlocks.forEach { UnlockRow(it, zone) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close), color = Brass, fontWeight = FontWeight.Bold) }
        },
        dismissButton = if (ranking.isNotEmpty()) {
            {
                val share = remember(book) { book.shareText(zone) }
                ShareAndCopy(
                    text = share,
                    clipLabel = stringResource(R.string.achievements),
                    shareTitle = stringResource(R.string.share_achievements_title),
                    shareDescription = stringResource(R.string.share_trophy_room_description),
                    copyDescription = stringResource(R.string.copy_trophy_room_description),
                    context = context
                )
            }
        } else null
    )
}

/** A player in the trophy room: "Ann · 9 of 20", "Latest: Hat trick · 14 Dec 2026", and a bar. */
@Composable
private fun TrophyPlayerRow(player: PlayerBadges, zone: ZoneId, onOpen: () -> Unit) {
    val latest = remember(player) { player.latestLine(zone) }
    val spoken = remember(player) { player.spokenSummary(zone) }
    val openLabel = stringResource(R.string.achievements_open_player, player.name)
    val total = Badge.values().size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowHeight(RowSpecs.BADGE_PLAYER)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    player.name,
                    color = CueCream,
                    fontSize = 15.sp,
                    lineHeight = LineSp.NAME.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = lines(1),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    player.countLabel(),
                    color = BrassLight,
                    fontSize = 13.sp,
                    lineHeight = LineSp.NAME.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Text(
                latest,
                color = OnSurfaceMuted,
                fontSize = 12.sp,
                lineHeight = LineSp.DETAIL.sp,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            ProgressBar(player.earnedCount.toFloat() / total, Brass)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = OnSurfaceMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** One of the latest unlocks: a small medal, "Ann · Hat trick" and the date. */
@Composable
private fun UnlockRow(unlock: Unlock, zone: ZoneId) {
    val date = remember(unlock) { unlock.dateLabel(zone) }
    val spoken = remember(unlock) { unlock.spoken(zone) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .rowHeight(RowSpecs.BADGE_UNLOCK)
            .padding(vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        BadgeMedal(unlock.badge, earned = true, size = 28.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${unlock.player} · ${unlock.badge.title}",
                color = CueCream,
                fontSize = 14.sp,
                lineHeight = LineSp.NAME.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis
            )
            Text(
                date,
                color = OnSurfaceMuted,
                fontSize = 12.sp,
                lineHeight = LineSp.DETAIL.sp,
                maxLines = lines(1),
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
