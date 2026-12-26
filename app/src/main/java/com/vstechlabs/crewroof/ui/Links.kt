package com.vstechlabs.crewroof.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toUri
import com.vstechlabs.crewroof.BuildConfig
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.Office

const val CONTACT = "vstechlabs.apps@gmail.com"

/** False while the app is only in testing tracks; true from the first production build (shows "Rate" in place of "Send feedback"). */
const val PLAY_PUBLIC = false

/** Everything that leaves the app opens in another app, as this one has no internet. */
object Links {
    fun play(ctx: Context) {
        val id = ctx.packageName
        if (open(ctx, Intent(Intent.ACTION_VIEW, "market://details?id=$id".toUri()).setPackage("com.android.vending"))) return
        if (!open(ctx, Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$id".toUri()))) Toast.makeText(ctx, R.string.no_play, Toast.LENGTH_LONG).show()
    }

    fun mail(ctx: Context) {
        val subject = Uri.encode("${ctx.getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}")
        if (!open(ctx, Intent(Intent.ACTION_SENDTO, "mailto:$CONTACT?subject=$subject".toUri()))) Toast.makeText(ctx, CONTACT, Toast.LENGTH_LONG).show()
    }

    /** A message for a client: straight to his WhatsApp chat when his number is known, else to any app. It is only sent when the user sends it there. */
    fun message(ctx: Context, phone: String, text: String) {
        val number = Office.whatsapp(phone)
        if (number != null && open(ctx, Intent(Intent.ACTION_VIEW, "https://wa.me/$number?text=${Uri.encode(text)}".toUri()))) return
        open(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
    }

    private fun open(ctx: Context, i: Intent) = try { ctx.startActivity(i); true } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
}
