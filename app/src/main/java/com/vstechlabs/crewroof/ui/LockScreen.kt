package com.vstechlabs.crewroof.ui

import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R

/** Shown instead of everything else until the phone's own lock was opened. */
@Composable
fun LockScreen(app: App) {
    val ctx = LocalContext.current
    val title = stringResource(R.string.app_name); val text = stringResource(R.string.lock_ask)
    val check = rememberLauncherForActivityResult(StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) app.lock.unlock() }
    /** The newer way needs a permission; this one is Android's own screen with fingerprint, face or PIN. */
    @Suppress("DEPRECATION")
    fun ask() {
        val i = ctx.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, text)
        // The phone no longer has a lock itself, so there is nothing to ask for.
        if (i == null) app.lock.unlock() else check.launch(i)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!asked) { asked = true; ask() } }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Line(Ic.LOCK, 48.dp, MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.locked), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        MainButton(stringResource(R.string.unlock), Modifier, onClick = ::ask)
    }
}
