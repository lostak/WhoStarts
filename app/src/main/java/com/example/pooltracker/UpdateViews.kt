package com.example.pooltracker

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallState
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Updates from Google Play, inside the app. When Play has a newer version, [check]
 * shows Play's own "Update available" sheet (at most once per version every few
 * days, and never mid-game: see [shouldOfferUpdate]). If the player taps Update,
 * it downloads in the background while they keep playing; once it's down,
 * [readyToInstall] turns on and the home screen shows the "Update ready" card,
 * whose Restart calls [install]. Play does the talking: the app itself still has
 * no internet access. On a copy not installed from Play (a debug build, say)
 * Play answers "not available" and nothing shows.
 */
class PlayUpdates(private val context: Context) {
    private val manager: AppUpdateManager? = runCatching { AppUpdateManagerFactory.create(context) }.getOrNull()

    /** An update has downloaded and is waiting for a restart. */
    var readyToInstall by mutableStateOf(false)
        private set

    private val listener = object : InstallStateUpdatedListener {
        override fun onStateUpdate(state: InstallState) {
            if (state.installStatus() == InstallStatus.DOWNLOADED) readyToInstall = true
        }
    }

    /** Hear when a download finishes while the app is open. Pair with [stop]. */
    fun start() {
        runCatching { manager?.registerListener(listener) }
    }

    fun stop() {
        runCatching { manager?.unregisterListener(listener) }
    }

    /**
     * Ask Play whether there's an update. Called whenever the app comes to the front:
     * picks up a download that finished in the background, or offers a new version
     * through [launcher] when [shouldOfferUpdate] says it's a good time.
     */
    fun check(launcher: ActivityResultLauncher<IntentSenderRequest>, lastGameAt: Long?) {
        val manager = manager ?: return
        runCatching {
            manager.appUpdateInfo
                .addOnSuccessListener { info -> onInfo(manager, info, launcher, lastGameAt) }
                .addOnFailureListener { /* Not from Play, or Play is unavailable: nothing to show. */ }
        }
    }

    private fun onInfo(
        manager: AppUpdateManager,
        info: AppUpdateInfo,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        lastGameAt: Long?
    ) {
        if (info.installStatus() == InstallStatus.DOWNLOADED) {
            readyToInstall = true
            return
        }
        val now = System.currentTimeMillis()
        val offer = shouldOfferUpdate(
            available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE,
            flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
            availableVersion = info.availableVersionCode(),
            lastAsk = Storage.loadUpdateAsk(context),
            lastGameAt = lastGameAt,
            now = now
        )
        if (!offer) return
        // Counted as asked whatever the answer, so "No thanks" isn't met again tomorrow.
        Storage.saveUpdateAsk(context, UpdateAsk(info.availableVersionCode(), now))
        runCatching {
            manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE))
        }
    }

    /** Restart into the downloaded update. Every result is already saved, so nothing is lost. */
    fun install() {
        runCatching { manager?.completeUpdate() }
    }
}

/**
 * The "Update ready" card at the top of the home screen once a new version has
 * downloaded: Restart now, or Later (it comes back next time the app opens).
 */
@Composable
fun UpdateReadyCard(onRestart: () -> Unit, onLater: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariant),
        border = BorderStroke(1.dp, Brass.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 12.dp, bottom = 8.dp)) {
            Text(
                stringResource(R.string.update_ready_title),
                color = CueCream,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(stringResource(R.string.update_ready_text, stringResource(R.string.app_name)), color = OnSurfaceMuted, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onLater) { Text(stringResource(R.string.update_later), color = OnSurfaceMuted) }
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = onRestart,
                    colors = ButtonDefaults.buttonColors(containerColor = Brass, contentColor = OnBrass)
                ) { Text(stringResource(R.string.update_restart), fontWeight = FontWeight.Bold) }
            }
        }
    }
}
