package com.example.catfeedsmart

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class EstadisticasActivity : AppCompatActivity() {
    private lateinit var actualizar: Button
    private lateinit var progreso: ProgressBar
    private lateinit var estado: TextView
    private lateinit var barras: FrameLayout
    private lateinit var circular: FrameLayout
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val zona = ZoneId.systemDefault()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_estadisticas)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        actualizar = findViewById(R.id.btnActualizarEstadisticas)
        progreso = findViewById(R.id.progressEstadisticas)
        estado = findViewById(R.id.tvEstadoEstadisticas)
        barras = findViewById(R.id.contenedorGraficoBarras)
        circular = findViewById(R.id.contenedorGraficoCircular)
        findViewById<Button>(R.id.btnVolverDashboard).setOnClickListener { finish() }
        actualizar.setOnClickListener { cargar() }
        cargar()
    }

    private fun cargar() {
        val uid = auth.currentUser?.uid ?: run {
            startActivity(Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
            return
        }
        val hoy = LocalDate.now(zona)
        val inicio = hoy.minusDays(6)
        actualizar.isEnabled = false
        progreso.visibility = View.VISIBLE
        estado.text = "Consultando registros..."
        db.collection("usuarios").document(uid).collection("historial")
            .orderBy("fechaHora", Query.Direction.DESCENDING)
            .limit(1001)
            .get()
            .addOnSuccessListener { datos ->
                if (isFinishing || isDestroyed || auth.currentUser?.uid != uid) return@addOnSuccessListener
                val dias = IntArray(7)
                var dispensaciones = 0; var bloqueos = 0; var reinicios = 0
                var lecturas = 0; var suficiente = 0; var poca = 0
                var analizados = 0
                val periodo = datos.documents.filter { doc ->
                    val dia = (doc.get("fechaHora") as? Timestamp)?.toDate()?.toInstant()?.atZone(zona)?.toLocalDate()
                    dia != null && !dia.isBefore(inicio) && !dia.isAfter(hoy)
                }
                for (doc in periodo.take(1000)) {
                    analizados++
                    when ((doc.get("tipoEvento") as? String)) {
                        "DISPENSACION" -> {
                            dispensaciones++
                            val dia = doc.getTimestamp("fechaHora")?.toDate()?.toInstant()?.atZone(zona)?.toLocalDate()
                            val indice = (0..6).firstOrNull { inicio.plusDays(it.toLong()) == dia }
                            if (indice != null) dias[indice]++
                        }
                        "BLOQUEO SEGURIDAD" -> bloqueos++
                        "REINICIO" -> reinicios++
                        "LECTURA" -> {
                            lecturas++
                            val distancia = (doc.get("distanciaCm") as? Number)?.toDouble()
                            if (distancia != null && distancia.isFinite() && distancia in 0.0..400.0) {
                                when ((doc.get("nivelComida") as? String)) {
                                    "COMIDA SUFICIENTE" -> suficiente++
                                    "POCA COMIDA" -> poca++
                                }
                            }
                        }
                    }
                }
                findViewById<TextView>(R.id.tvDispensaciones).text = dispensaciones.toString()
                findViewById<TextView>(R.id.tvBloqueos).text = bloqueos.toString()
                findViewById<TextView>(R.id.tvReinicios).text = reinicios.toString()
                findViewById<TextView>(R.id.tvLecturas).text = lecturas.toString()
                val formato = DateTimeFormatter.ofPattern("dd/MM")
                val etiquetas = (0..6).map { inicio.plusDays(it.toLong()).format(formato) }
                barras.removeAllViews()
                barras.addView(GraficoBarras(this, dias, etiquetas), FrameLayout.LayoutParams(-1, -1))
                circular.removeAllViews()
                circular.addView(GraficoCircular(this, suficiente, poca), FrameLayout.LayoutParams(-1, -1))
                val avisos = mutableListOf("$analizados registros analizados en los últimos 7 días.")
                if (datos.metadata.isFromCache) avisos.add("Datos de caché: pueden estar incompletos o desactualizados.")
                if (datos.size() > 1000) avisos.add("Consulta limitada a los 1.000 registros más recientes; el período puede estar incompleto.")
                if (!datos.metadata.isFromCache && datos.size() <= 1000) avisos.add("Datos actualizados.")
                estado.text = avisos.joinToString("\n")
                Log.i("CatFeedEstadisticas", "Consulta correcta: $analizados registros; cache=${datos.metadata.isFromCache}")
                terminarCarga()
            }
            .addOnFailureListener { error ->
                Log.e("CatFeedEstadisticas", "Error al consultar Firestore", error)
                if (isFinishing || isDestroyed) return@addOnFailureListener
                estado.text = "Error al consultar datos: ${error.localizedMessage}"
                terminarCarga()
            }
    }

    private fun terminarCarga() {
        progreso.visibility = View.GONE
        actualizar.isEnabled = true
    }

    private class GraficoBarras(context: Context, private val datos: IntArray,
                                private val etiquetas: List<String>) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        init { contentDescription = etiquetas.zip(datos.toList()).joinToString { "${it.first}: ${it.second} dispensaciones" } }
        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val d = resources.displayMetrics.density
            val w = width.toFloat(); val h = height.toFloat()
            val base = h - 30*d; val alto = (base - 32*d).coerceAtLeast(1f)
            val paso = (w - 12*d)/7f
            val max = (datos.maxOrNull() ?: 0).coerceAtLeast(1)
            p.textAlign = Paint.Align.CENTER; p.textSize = 11*d
            p.color = Color.LTGRAY; c.drawLine(6*d, base, w-6*d, base, p)
            datos.forEachIndexed { i, valor ->
                val x = 6*d + paso*(i+0.5f)
                val y = base - alto*valor/max
                p.color = Color.rgb(46,125,50)
                if (valor > 0) c.drawRoundRect(x-paso*0.29f,y,x+paso*0.29f,base,4*d,4*d,p)
                c.drawText(valor.toString(),x,y-6*d,p)
                p.color = Color.DKGRAY
                c.drawText(etiquetas[i],x,base+18*d,p)
            }
        }
    }

    private class GraficoCircular(context: Context, private val suficiente: Int,
                                  private val poca: Int) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        init { contentDescription = "Lecturas válidas: $suficiente con comida suficiente, $poca con poca comida" }
        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val d = resources.displayMetrics.density
            val w = width.toFloat(); val h = height.toFloat()
            val total = suficiente + poca
            val radio = minOf(w/2-16*d, (h-65*d)/2).coerceAtLeast(1f)
            val cx = w/2; val cy = radio+8*d
            val rect = RectF(cx-radio,cy-radio,cx+radio,cy+radio)
            val verde = Color.rgb(46,125,50); val rojo = Color.rgb(198,40,40)
            val porcentaje = if (total == 0) 0 else (100.0*suficiente/total).let { kotlin.math.round(it).toInt() }
            p.style = Paint.Style.FILL
            p.color = Color.LTGRAY; c.drawCircle(cx,cy,radio,p)
            if (total > 0) {
                val angulo = 360f*suficiente/total
                p.color = verde; c.drawArc(rect,-90f,angulo,true,p)
                p.color = rojo; c.drawArc(rect,-90f+angulo,360f-angulo,true,p)
            }
            p.color = Color.WHITE; c.drawCircle(cx,cy,radio*0.68f,p)
            p.textAlign = Paint.Align.CENTER; p.textSize = 22*d; p.color = Color.DKGRAY
            c.drawText(if(total == 0) "—" else "$porcentaje%",cx,cy+7*d,p)
            p.textSize = 12*d; p.color = verde
            c.drawText("Comida suficiente: $suficiente ($porcentaje%)",cx,h-30*d,p)
            p.color = rojo
            c.drawText("Poca comida: $poca (${if(total == 0) 0 else 100-porcentaje}%)",cx,h-10*d,p)
        }
    }
}
