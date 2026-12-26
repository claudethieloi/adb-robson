package com.robson.agente

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import android.Manifest
import android.net.Uri

// Tela única e simples: o cliente cola o endereço do servidor (dado pelo
// Thiago, algo como "100.65.xx.xx:5590") e um código/token de identificação,
// aperta "Conectar" e pronto — o app fica rodando em segundo plano.
class MainActivity : AppCompatActivity() {

    private lateinit var prefs: android.content.SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("agente_robson", Context.MODE_PRIVATE)

        val inputServidor = findViewById<EditText>(R.id.inputServidor)
        val inputToken = findViewById<EditText>(R.id.inputToken)
        val textoStatus = findViewById<TextView>(R.id.textoStatus)
        val botaoConectar = findViewById<Button>(R.id.botaoConectar)
        val botaoBateria = findViewById<Button>(R.id.botaoBateria)

        inputServidor.setText(prefs.getString("servidor", ""))
        inputToken.setText(prefs.getString("token", ""))

        if (Build.VERSION.SDK_INT >= 33) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        botaoConectar.setOnClickListener {
            val servidor = inputServidor.text.toString().trim()
            val token = inputToken.text.toString().trim()
            if (servidor.isEmpty() || token.isEmpty()) {
                textoStatus.text = "Preencha o endereço do servidor e o código."
                return@setOnClickListener
            }
            prefs.edit().putString("servidor", servidor).putString("token", token).apply()

            val intent = Intent(this, AgenteService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            textoStatus.text = "Conectando... Pode deixar essa tela ou fechar o app, a conexão continua em segundo plano."
        }

        // Pede pro cliente desativar a otimização de bateria pra esse app,
        // senão o Android (principalmente Xiaomi/Samsung) mata a conexão
        // em segundo plano sozinho depois de um tempo.
        botaoBateria.setOnClickListener {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            } catch (e: Exception) {
                textoStatus.text = "Não consegui abrir a configuração de bateria automaticamente. Abra manualmente em Configurações > Bateria > Sem restrições, pra este app."
            }
        }
    }
}
