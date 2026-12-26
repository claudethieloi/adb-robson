package com.robson.agente

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import okhttp3.*
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

// Serviço em primeiro plano que mantém uma conexão WebSocket aberta com o
// servidor do Thiago (no PC dele, via Tailscale). É o equivalente ao "scrcpy
// + adb connect", mas sem depender da depuração sem fio do Android — por
// isso não cai quando o aparelho reinicia, nem perde pareamento.
class AgenteService : Service() {

    private lateinit var client: OkHttpClient
    private var webSocket: WebSocket? = null
    private val handler = Handler(Looper.getMainLooper())
    private var tentativasReconexao = 0
    private var destruido = false

    companion object {
        const val CANAL_ID = "agente_robson_canal"
        const val NOTIF_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        client = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS) // mantém a conexão viva
            .build()
        criarCanalNotificacao()
        startForeground(NOTIF_ID, montarNotificacao("Conectando ao painel..."))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        conectar()
        return START_STICKY // Android tenta religar o serviço se for morto
    }

    private fun conectar() {
        val prefs = getSharedPreferences("agente_robson", Context.MODE_PRIVATE)
        val servidor = prefs.getString("servidor", null)
        val token = prefs.getString("token", null)
        if (servidor.isNullOrEmpty() || token.isNullOrEmpty()) return

        val url = "ws://$servidor/agente?token=$token"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                tentativasReconexao = 0
                atualizarNotificacao("Conectado ao painel")
                enviarInfo(ws)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                tratarComando(ws, text)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                atualizarNotificacao("Desconectado, tentando de novo...")
                agendarReconexao()
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                atualizarNotificacao("Sem conexão, tentando de novo...")
                agendarReconexao()
            }
        })
    }

    // Tenta reconectar com espera crescente (5s, 10s, 20s... até 60s no
    // máximo), pra não ficar martelando o servidor nem gastar bateria à toa.
    private fun agendarReconexao() {
        if (destruido) return
        tentativasReconexao++
        val espera = minOf(60_000L, 5_000L * tentativasReconexao)
        handler.postDelayed({ if (!destruido) conectar() }, espera)
    }

    private fun enviarInfo(ws: WebSocket) {
        val info = JSONObject()
        info.put("tipo", "ola")
        info.put("modelo", Build.MODEL)
        info.put("fabricante", Build.MANUFACTURER)
        info.put("android", Build.VERSION.RELEASE)
        info.put("bateria", obterBateria())
        ws.send(info.toString())
    }

    private fun obterBateria(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    // Processa comandos simples vindos do painel. Dá pra ir acrescentando
    // mais "tipo" de comando aqui conforme a necessidade, sem mexer no resto.
    private fun tratarComando(ws: WebSocket, texto: String) {
        try {
            val json = JSONObject(texto)
            when (json.optString("tipo")) {
                "ping" -> {
                    val resp = JSONObject()
                    resp.put("tipo", "pong")
                    resp.put("bateria", obterBateria())
                    ws.send(resp.toString())
                }
                "notificar" -> {
                    // Útil pra testar que o comando chegou de verdade no aparelho.
                    atualizarNotificacao(json.optString("texto", "Comando recebido do painel"))
                }
            }
        } catch (e: Exception) {
            // mensagem mal formada, ignora
        }
    }

    private fun criarCanalNotificacao() {
        if (Build.VERSION.SDK_INT >= 26) {
            val canal = NotificationChannel(CANAL_ID, "Controle Robson", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(canal)
        }
    }

    private fun montarNotificacao(texto: String): Notification {
        return NotificationCompat.Builder(this, CANAL_ID)
            .setContentTitle("Controle ADB Robson")
            .setContentText(texto)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setOngoing(true)
            .build()
    }

    private fun atualizarNotificacao(texto: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, montarNotificacao(texto))
    }

    override fun onDestroy() {
        destruido = true
        webSocket?.close(1000, null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
