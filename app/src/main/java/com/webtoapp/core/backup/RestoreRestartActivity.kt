package com.webtoapp.core.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import com.webtoapp.ui.MainActivity
import kotlin.system.exitProcess

class RestoreRestartActivity : Activity() {
    companion object {
        private const val EXIT = "exit"

        fun restart(context: Context) {
            val exit = Messenger(Handler(Looper.getMainLooper()) { exitProcess(0) })
            context.startActivity(
                Intent(context, RestoreRestartActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra(EXIT, exit)
            )
        }
    }

    private var started = false
    private var ready = false
    private val death = IBinder.DeathRecipient { runOnUiThread {
        ready = true
        launchWhenResumed()
    } }

    override fun onPostResume() {
        super.onPostResume()
        if (!started) {
            started = true
            val exit = androidx.core.content.IntentCompat.getParcelableExtra(intent, EXIT, Messenger::class.java)
            if (exit == null) {
                finish()
                return
            }
            try {
                exit.binder.linkToDeath(death, 0)
                exit.send(Message.obtain())
            } catch (dead: RemoteException) {
                ready = true
            }
        }
        launchWhenResumed()
    }

    private fun launchWhenResumed() {
        if (!ready || isFinishing || isDestroyed || !hasWindowFocus()) return
        ready = false
        startActivity(Intent.makeRestartActivityTask(android.content.ComponentName(this, MainActivity::class.java)))
        finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) launchWhenResumed()
    }
}
