package com.robson.agente

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

// Faz o app religar a conexão sozinho quando o celular reinicia — assim o
// cliente não precisa abrir o app de novo toda vez (diferente do ADB, que
// exige reparear manualmente após cada reboot).
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("agente_robson", Context.MODE_PRIVATE)
            val servidor = prefs.getString("servidor", null)
            val token = prefs.getString("token", null)
            if (!servidor.isNullOrEmpty() && !token.isNullOrEmpty()) {
                val svc = Intent(context, AgenteService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(svc) else context.startService(svc)
            }
        }
    }
}
