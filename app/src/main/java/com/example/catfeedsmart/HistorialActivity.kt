package com.example.catfeedsmart

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.text.SimpleDateFormat
import java.util.Locale

class HistorialActivity : AppCompatActivity() {

    // FIREBASE
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    // COMPONENTES DE LA INTERFAZ
    private lateinit var spinnerFiltroEventos: Spinner
    private lateinit var btnActualizarHistorial: Button
    private lateinit var btnVolverDashboard: Button
    private lateinit var tvCantidadRegistros: TextView
    private lateinit var tvEstadoHistorial: TextView
    private lateinit var progressHistorial: ProgressBar
    private lateinit var contenedorHistorial: LinearLayout

    // COLORES DE CATFEED SMART
    private val verde = Color.parseColor("#2E7D32")
    private val rojo = Color.parseColor("#C62828")
    private val naranja = Color.parseColor("#EF6C00")
    private val azul = Color.parseColor("#1565C0")
    private val gris = Color.parseColor("#757575")
    private val negro = Color.parseColor("#212121")
    private val blanco = Color.parseColor("#FFFFFF")

    // CONTROL DE CONSULTAS
    private var cargando = false
    private var datosDesdeCache = false
    private var consultaExitosa = false

    // REGISTROS RECUPERADOS DE FIRESTORE
    private val registrosHistorial = mutableListOf<RegistroHistorial>()

    // OPCIONES DE FILTRADO
    private val filtrosEventos = linkedMapOf(
        "Todos los eventos" to "",
        "Lecturas del sensor" to "LECTURA",
        "Cambios de nivel de comida" to "CAMBIO NIVEL",
        "Dispensaciones de comida" to "DISPENSACION",
        "Bloqueos de seguridad" to "BLOQUEO SEGURIDAD",
        "Reinicios del sistema" to "REINICIO",
        "Activaciones del alimentador" to "ACTIVACION",
        "Detenciones del alimentador" to "DETENCION",
        "Errores del sensor" to "ERROR SENSOR"
    )

    // MODELO DE LOS REGISTROS
    private data class RegistroHistorial(
        val distanciaCm: Double?,
        val nivelComida: String,
        val estadoSistema: String,
        val intentos: Long?,
        val tipoEvento: String,
        val fechaHora: String
    )

    // CONFIGURACION INICIAL
    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContentView(R.layout.activity_historial)

        ViewCompat.setOnApplyWindowInsetsListener(
            findViewById(R.id.main)
        ) { v, insets ->

            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

            v.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )

            insets
        }

        // INICIALIZAR FIREBASE
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        // VERIFICAR SESION
        if (auth.currentUser == null) {

            volverAlLogin()
            return
        }

        // VINCULAR COMPONENTES
        spinnerFiltroEventos =
            findViewById(R.id.spinnerFiltroEventos)

        btnActualizarHistorial =
            findViewById(R.id.btnActualizarHistorial)

        btnVolverDashboard =
            findViewById(R.id.btnVolverDashboard)

        tvCantidadRegistros =
            findViewById(R.id.tvCantidadRegistros)

        tvEstadoHistorial =
            findViewById(R.id.tvEstadoHistorial)

        progressHistorial =
            findViewById(R.id.progressHistorial)

        contenedorHistorial =
            findViewById(R.id.contenedorHistorial)

        // CONFIGURAR SELECTOR
        configurarSelector()

        // BOTON ACTUALIZAR
        btnActualizarHistorial.setOnClickListener {

            cargarHistorial()
        }

        // BOTON VOLVER
        btnVolverDashboard.setOnClickListener {

            finish()
        }

        // CARGAR REGISTROS AUTOMATICAMENTE
        cargarHistorial()
    }

    // CONFIGURAR SELECTOR DE EVENTOS
    private fun configurarSelector() {

        val adaptador = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            filtrosEventos.keys.toList()
        )

        adaptador.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        spinnerFiltroEventos.adapter = adaptador

        spinnerFiltroEventos.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    if (!cargando && consultaExitosa) {
                        aplicarFiltro()
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {
                    // NO REALIZAR ACCIONES
                }
            }
    }

    // APLICAR FILTRO SELECCIONADO
    private fun aplicarFiltro() {

        val opcionSeleccionada = spinnerFiltroEventos.selectedItem
            ?.toString() ?: "Todos los eventos"

        val tipoEvento = filtrosEventos[opcionSeleccionada] ?: ""

        val registrosFiltrados = if (tipoEvento.isEmpty()) {
            registrosHistorial.toList()
        } else {
            registrosHistorial.filter { it.tipoEvento == tipoEvento }
        }

        mostrarRegistros(registrosFiltrados)

        if (registrosFiltrados.isEmpty() && tipoEvento.isNotEmpty()) {
            tvEstadoHistorial.text =
                "No existen registros recientes para el evento seleccionado."
            tvEstadoHistorial.setTextColor(gris)
            tvEstadoHistorial.visibility = View.VISIBLE
        }

        tvCantidadRegistros.text =
            "Registros mostrados: ${registrosFiltrados.size} de ${registrosHistorial.size}"

        // CONSERVAR AVISO DE CACHE AL CAMBIAR EL FILTRO
        if (datosDesdeCache) {
            val aviso = "Mostrando datos locales. El historial podría no estar actualizado."
            tvEstadoHistorial.text = if (registrosFiltrados.isEmpty()) {
                "${tvEstadoHistorial.text}\n$aviso"
            } else {
                aviso
            }
            tvEstadoHistorial.setTextColor(naranja)
            tvEstadoHistorial.visibility = View.VISIBLE
        }
    }

    // CONSULTAR HISTORIAL EN FIRESTORE
    private fun cargarHistorial() {

        if (cargando) {
            return
        }

        val usuario = auth.currentUser

        if (usuario == null) {

            volverAlLogin()
            return
        }

        val uid = usuario.uid

        mostrarCarga(true)

        consultaExitosa = false
        datosDesdeCache = false
        registrosHistorial.clear()

        contenedorHistorial.removeAllViews()

        tvCantidadRegistros.text = "Registros recientes"

        tvEstadoHistorial.text = "Consultando historial..."
        tvEstadoHistorial.setTextColor(gris)
        tvEstadoHistorial.visibility = View.VISIBLE

        db.collection("usuarios")
            .document(uid)
            .collection("historial")
            .orderBy(
                "fechaHora",
                Query.Direction.DESCENDING
            )
            .limit(50)
            .get()
            .addOnSuccessListener { resultado ->

                if (isFinishing || isDestroyed) {
                    return@addOnSuccessListener
                }

                if (auth.currentUser?.uid != uid) {

                    volverAlLogin()
                    return@addOnSuccessListener
                }

                mostrarCarga(false)

                val registros =
                    mutableListOf<RegistroHistorial>()

                val formatoFecha = SimpleDateFormat(
                    "dd/MM/yyyy - HH:mm:ss",
                    Locale.getDefault()
                )

                for (documento in resultado.documents) {

                    val distancia =
                        (documento.get("distanciaCm") as? Number)
                            ?.toDouble()

                    val nivel =
                        documento.get("nivelComida") as? String
                            ?: "DESCONOCIDO"

                    val estado =
                        documento.get("estadoSistema") as? String
                            ?: "DESCONOCIDO"

                    val intentos =
                        (documento.get("intentos") as? Number)
                            ?.toLong()

                    val evento =
                        documento.get("tipoEvento") as? String
                            ?: "DESCONOCIDO"

                    val timestamp =
                        documento.get("fechaHora")
                                as? com.google.firebase.Timestamp

                    val fecha = if (timestamp != null) {

                        formatoFecha.format(timestamp.toDate())

                    } else {

                        "Fecha pendiente o no disponible"
                    }

                    val registro = RegistroHistorial(
                        distanciaCm = distancia,
                        nivelComida = nivel,
                        estadoSistema = estado,
                        intentos = intentos,
                        tipoEvento = evento,
                        fechaHora = fecha
                    )

                    registros.add(registro)
                }

                // GUARDAR REGISTROS Y APLICAR FILTRO
                registrosHistorial.clear()
                registrosHistorial.addAll(registros)
                datosDesdeCache = resultado.metadata.isFromCache
                consultaExitosa = true
                aplicarFiltro()
            }
            .addOnFailureListener { error ->

                if (isFinishing || isDestroyed) {
                    return@addOnFailureListener
                }

                mostrarCarga(false)

                tvCantidadRegistros.text = "Historial"

                tvEstadoHistorial.text =
                    "No se pudo cargar el historial.\n" +
                            "Comprueba tu conexión e intenta nuevamente."

                tvEstadoHistorial.setTextColor(rojo)

                tvEstadoHistorial.visibility = View.VISIBLE

                android.util.Log.e(
                    "CatFeedHistorial",
                    "Error al consultar Firestore",
                    error
                )
            }
    }

    // MOSTRAR INDICADOR DE CARGA
    private fun mostrarCarga(estado: Boolean) {

        cargando = estado

        progressHistorial.visibility = if (estado) {

            View.VISIBLE

        } else {

            View.GONE
        }

        btnActualizarHistorial.isEnabled = !estado
        spinnerFiltroEventos.isEnabled = !estado

        btnActualizarHistorial.alpha = if (estado) {

            0.5f

        } else {

            1.0f
        }
    }

    // MOSTRAR REGISTROS RECUPERADOS
    private fun mostrarRegistros(
        registros: List<RegistroHistorial>
    ) {

        contenedorHistorial.removeAllViews()

        tvCantidadRegistros.text =
            "Registros recientes: ${registros.size}"

        if (registros.isEmpty()) {

            tvEstadoHistorial.text =
                "Todavía no tienes registros en el historial."

            tvEstadoHistorial.setTextColor(gris)

            tvEstadoHistorial.visibility = View.VISIBLE

            return
        }

        tvEstadoHistorial.visibility = View.GONE

        for (registro in registros) {

            crearTarjetaRegistro(registro)
        }
    }

    // CREAR TARJETA PARA CADA EVENTO
    private fun crearTarjetaRegistro(
        registro: RegistroHistorial
    ) {

        val colorEvento = obtenerColorEvento(registro)

        val tituloEvento = obtenerTituloEvento(registro)

        val iconoEvento = obtenerIconoEvento(registro)

        // TARJETA PRINCIPAL
        val tarjeta = MaterialCardView(this)

        val parametrosTarjeta = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        parametrosTarjeta.setMargins(
            dp(2),
            dp(2),
            dp(2),
            dp(12)
        )

        tarjeta.layoutParams = parametrosTarjeta

        tarjeta.radius = dp(16).toFloat()

        tarjeta.cardElevation = dp(2).toFloat()

        tarjeta.setCardBackgroundColor(blanco)

        tarjeta.strokeWidth = dp(1)

        tarjeta.setStrokeColor(
            ColorStateList.valueOf(
                Color.parseColor("#E0E0E0")
            )
        )

        // CONTENEDOR DE INFORMACION
        val contenido = LinearLayout(this)

        contenido.orientation = LinearLayout.VERTICAL

        contenido.setPadding(
            dp(16),
            dp(16),
            dp(16),
            dp(16)
        )

        // TITULO DEL EVENTO
        agregarTexto(
            contenido,
            "$iconoEvento  $tituloEvento",
            17f,
            colorEvento,
            true
        )

        // TIPO DE EVENTO
        agregarTexto(
            contenido,
            "Evento: ${registro.tipoEvento}",
            12f,
            gris
        )

        // DISTANCIA
        val distanciaTexto =
            if (registro.distanciaCm != null) {

                String.format(
                    Locale.getDefault(),
                    "%.2f cm",
                    registro.distanciaCm
                )

            } else {

                "No disponible"
            }

        agregarTexto(
            contenido,
            "Distancia: $distanciaTexto",
            14f,
            negro
        )

        // NIVEL DE COMIDA
        agregarTexto(
            contenido,
            "Nivel: ${registro.nivelComida}",
            13f,
            negro
        )

        // ESTADO DEL SISTEMA
        agregarTexto(
            contenido,
            "Estado: ${registro.estadoSistema}",
            13f,
            negro
        )

        // INTENTOS DE DISPENSACION
        val intentosTexto =
            registro.intentos?.let { "$it de 5" }
                ?: "No disponible"

        agregarTexto(
            contenido,
            "Intentos: $intentosTexto",
            13f,
            negro
        )

        // FECHA Y HORA
        agregarTexto(
            contenido,
            "Fecha: ${registro.fechaHora}",
            12f,
            gris
        )

        tarjeta.addView(contenido)

        contenedorHistorial.addView(tarjeta)
    }

    // CREAR TEXTOS DINAMICAMENTE
    private fun agregarTexto(
        contenedor: LinearLayout,
        mensaje: String,
        tamano: Float,
        color: Int,
        negrita: Boolean = false
    ) {

        val texto = TextView(this)

        texto.text = mensaje

        texto.textSize = tamano

        texto.setTextColor(color)

        if (negrita) {

            texto.setTypeface(
                Typeface.DEFAULT,
                Typeface.BOLD
            )
        }

        val parametros = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        parametros.bottomMargin = dp(5)

        texto.layoutParams = parametros

        contenedor.addView(texto)
    }

    // OBTENER TITULO SEGUN EVENTO
    private fun obtenerTituloEvento(
        registro: RegistroHistorial
    ): String {

        return when (registro.tipoEvento) {

            "LECTURA" -> {

                when (registro.nivelComida) {

                    "COMIDA SUFICIENTE" ->
                        "Comida suficiente"

                    "POCA COMIDA" ->
                        "Poca comida"

                    else ->
                        "Lectura del sensor"
                }
            }

            "CAMBIO NIVEL" ->
                "Cambio en el nivel de comida"

            "DISPENSACION" ->
                "Dispensación de comida"

            "BLOQUEO SEGURIDAD" ->
                "Bloqueo de seguridad"

            "REINICIO" ->
                "Sistema reiniciado"

            "ACTIVACION" ->
                "Alimentador activado"

            "DETENCION" ->
                "Alimentador detenido"

            "ERROR SENSOR" ->
                "Error del sensor"

            else ->
                "Evento del alimentador"
        }
    }

    // OBTENER COLOR SEGUN EVENTO
    private fun obtenerColorEvento(
        registro: RegistroHistorial
    ): Int {

        return when (registro.tipoEvento) {

            "BLOQUEO SEGURIDAD",
            "DETENCION",
            "ERROR SENSOR" -> rojo

            "DISPENSACION" -> naranja

            "REINICIO" -> azul

            "ACTIVACION" -> verde

            "LECTURA",
            "CAMBIO NIVEL" -> {

                when (registro.nivelComida) {

                    "COMIDA SUFICIENTE" -> verde

                    "POCA COMIDA" -> rojo

                    else -> gris
                }
            }

            else -> gris
        }
    }

    // OBTENER ICONO SEGUN EVENTO
    private fun obtenerIconoEvento(
        registro: RegistroHistorial
    ): String {

        return when (registro.tipoEvento) {

            "LECTURA" -> "🥣"

            "CAMBIO NIVEL" -> "📊"

            "DISPENSACION" -> "🍽️"

            "BLOQUEO SEGURIDAD" -> "⚠️"

            "REINICIO" -> "🔄"

            "ACTIVACION" -> "▶️"

            "DETENCION" -> "⏹️"

            "ERROR SENSOR" -> "❌"

            else -> "📋"
        }
    }

    // CONVERTIR DP A PIXELES
    private fun dp(valor: Int): Int {

        return (
                valor * resources.displayMetrics.density + 0.5f
                ).toInt()
    }

    // REGRESAR AL LOGIN SI NO EXISTE SESION
    private fun volverAlLogin() {

        val intent = Intent(
            this,
            MainActivity::class.java
        )

        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)

        finish()
    }
}
