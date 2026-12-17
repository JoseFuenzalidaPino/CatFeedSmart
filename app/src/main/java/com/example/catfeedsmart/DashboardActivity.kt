package com.example.catfeedsmart

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.UUID
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import org.json.JSONObject

class DashboardActivity : AppCompatActivity() {

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val tagFirestore = "CatFeedFirestore"

    private lateinit var auth: FirebaseAuth
    private lateinit var mqttClient: MqttAsyncClient

    // ELEMENTOS DEL DASHBOARD
    private lateinit var tvConexion: TextView
    private lateinit var tvConexionAlimentador: TextView
    private lateinit var tvNivelComida: TextView
    private lateinit var tvEstadoSistema: TextView

    private lateinit var btnActivar: Button
    private lateinit var btnDetener: Button
    private lateinit var btnReiniciar: Button

    private lateinit var cardAlertaSeguridad: MaterialCardView

    // CONFIGURACION MQTT
    private val broker = BuildConfig.MQTT_BROKER
    private val mqttUsername = BuildConfig.MQTT_USERNAME
    private val mqttPassword = BuildConfig.MQTT_PASSWORD
    private val fabricaTLS by lazy { crearFabricaTLS() }

    private val topicEstado = "catfeed/demo2026/estado"
    private val topicControl = "catfeed/demo2026/control"
    private val topicHeartbeat = "catfeed/demo2026/heartbeat"
    private val topicTelemetria = "catfeed/demo2026/telemetria"
    private val tagTelemetria = "CatFeedTelemetria"

    // COLORES
    private val verde = Color.parseColor("#2E7D32")
    private val rojo = Color.parseColor("#C62828")
    private val gris = Color.parseColor("#757575")
    private val naranja = Color.parseColor("#EF6C00")

    // VARIABLES DEL SISTEMA
    @Volatile
    private var cerrando = false

    private var conexionDisponible = false
    private var alimentadorConectado = false
    private var bloqueoSeguridad = false
    private var reinicioPendiente = false

    // CONFIGURACION HEARTBEAT
    private val tiempoLimiteHeartbeat = 10000L
    private val intervaloVerificacion = 1000L

    private var ultimoHeartbeat = 0L
    private var inicioEsperaHeartbeat = 0L

    private val handler = Handler(Looper.getMainLooper())

    // REINTENTAR CONEXION MQTT
    private val reintentarConexion = Runnable {
        conectarMQTT()
    }

    // TIEMPO LIMITE DE CONFIRMACION DEL REINICIO
    private val tiempoLimiteReinicio = Runnable {

        if (reinicioPendiente && !cerrando) {

            reinicioPendiente = false

            actualizarControles()

            Toast.makeText(
                this,
                "No se recibió confirmación del reinicio",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // VERIFICAR CONEXION DEL ALIMENTADOR
    private val verificarHeartbeat = object : Runnable {

        override fun run() {

            if (cerrando) return

            if (conexionDisponible) {

                val ahora = SystemClock.elapsedRealtime()

                val referencia = if (alimentadorConectado) {
                    ultimoHeartbeat
                } else {
                    inicioEsperaHeartbeat
                }

                if (ahora - referencia >= tiempoLimiteHeartbeat) {

                    mostrarAlimentadorDesconectado()
                }
            }

            handler.postDelayed(
                this,
                intervaloVerificacion
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContentView(R.layout.activity_dashboard)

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

        val usuario = auth.currentUser

        if (usuario == null) {

            volverAlLogin()
            return
        }

        // VINCULAR ELEMENTOS DEL XML
        val tvBienvenida =
            findViewById<TextView>(R.id.tvBienvenida)

        val btnCerrarSesion =
            findViewById<Button>(R.id.btnCerrarSesion)

        val btnVerHistorial =
            findViewById<Button>(R.id.btnVerHistorial)

        val btnVerEstadisticas =
            findViewById<Button>(R.id.btnVerEstadisticas)

        tvConexion =
            findViewById(R.id.tvConexion)

        tvConexionAlimentador =
            findViewById(R.id.tvConexionAlimentador)

        tvNivelComida =
            findViewById(R.id.tvNivelComida)

        tvEstadoSistema =
            findViewById(R.id.tvEstadoSistema)

        btnActivar =
            findViewById(R.id.btnActivar)

        btnDetener =
            findViewById(R.id.btnDetener)

        btnReiniciar =
            findViewById(R.id.btnReiniciar)

        cardAlertaSeguridad =
            findViewById(R.id.cardAlertaSeguridad)

        // BIENVENIDA PERSONALIZADA
        val nombre = usuario.displayName
            ?: usuario.email
            ?: "Usuario"

        tvBienvenida.text = "¡Bienvenido, $nombre!"

        // ESTADO INICIAL
        cardAlertaSeguridad.visibility = View.GONE

        tvConexionAlimentador.text =
            "● Esperando conexión del alimentador..."

        tvConexionAlimentador.setTextColor(gris)

        actualizarControles()

        // BOTON ACTIVAR
        btnActivar.setOnClickListener {

            if (!bloqueoSeguridad) {

                enviarComando("ACTIVAR")
            }
        }

        // BOTON DETENER
        btnDetener.setOnClickListener {

            enviarComando("DETENER")
        }

        // BOTON REINICIAR
        btnReiniciar.setOnClickListener {

            confirmarReinicio()
        }

        // BOTON VER HISTORIAL
        btnVerHistorial.setOnClickListener {

            startActivity(Intent(this, HistorialActivity::class.java))
        }

        btnVerEstadisticas.setOnClickListener {
            startActivity(Intent(this, EstadisticasActivity::class.java))
        }

        // BOTON CERRAR SESION
        btnCerrarSesion.setOnClickListener {

            desconectarMQTT()

            auth.signOut()

            Toast.makeText(
                this,
                "Sesión cerrada correctamente",
                Toast.LENGTH_SHORT
            ).show()

            volverAlLogin()
        }

        // INICIAR VERIFICACION DEL HEARTBEAT
        handler.postDelayed(
            verificarHeartbeat,
            intervaloVerificacion
        )

        // INICIAR COMUNICACION MQTT
        inicializarMQTT()
    }

    // INICIALIZAR CLIENTE MQTT
    private fun inicializarMQTT() {

        try {

            val clientId = "CatFeedAndroid-" +
                    UUID.randomUUID().toString().take(8)

            mqttClient = MqttAsyncClient(
                broker,
                clientId,
                MemoryPersistence()
            )

            mqttClient.setCallback(
                object : MqttCallbackExtended {

                    override fun connectComplete(
                        reconnect: Boolean,
                        serverURI: String?
                    ) {
                        Log.i("CatFeedTLS", "Conexion MQTT TLS establecida")

                        runOnUiThread {

                            if (!cerrando) {

                                handler.removeCallbacks(
                                    reintentarConexion
                                )

                                conexionDisponible = false
                                alimentadorConectado = false

                                tvConexion.text =
                                    "● Conectado al broker MQTT"

                                tvConexion.setTextColor(verde)

                                tvConexionAlimentador.text =
                                    "● Esperando conexión del alimentador..."

                                tvConexionAlimentador.setTextColor(gris)

                                actualizarControles()

                                suscribirTopicos()
                            }
                        }
                    }

                    override fun connectionLost(
                        cause: Throwable?
                    ) {

                        runOnUiThread {

                            if (!cerrando) {

                                gestionarPerdidaConexion()
                            }
                        }
                    }

                    override fun messageArrived(
                        topic: String?,
                        message: MqttMessage?
                    ) {

                        val contenido = message?.payload
                            ?.toString(Charsets.UTF_8)
                            ?.trim()
                            ?: return

                        // IGNORAR MENSAJES RETENIDOS
                        if (message.isRetained) return

                        val recibidoEn =
                            SystemClock.elapsedRealtime()

                        runOnUiThread {

                            if (!cerrando &&
                                conexionDisponible &&
                                mqttClient.isConnected
                            ) {

                                when (topic) {

                                    topicHeartbeat -> {

                                        if (SystemClock.elapsedRealtime() -
                                            recibidoEn < tiempoLimiteHeartbeat
                                        ) {

                                            procesarHeartbeat(
                                                contenido.uppercase(),
                                                recibidoEn
                                            )
                                        }
                                    }

                                    topicTelemetria -> {
                                        procesarTelemetria(contenido)
                                    }

                                    topicEstado -> {

                                        if (alimentadorConectado &&
                                            SystemClock.elapsedRealtime() -
                                            ultimoHeartbeat < tiempoLimiteHeartbeat
                                        ) {

                                            actualizarEstado(contenido.uppercase())
                                        }
                                    }
                                }
                            }
                        }
                    }

                    override fun deliveryComplete(
                        token: IMqttDeliveryToken?
                    ) {
                        // Publicacion completada
                    }
                }
            )

            conectarMQTT()

        } catch (e: Exception) {

            tvConexion.text =
                "● Error de conexión"

            tvConexion.setTextColor(rojo)

            conexionDisponible = false

            actualizarControles()
        }
    }

    // VALIDAR CERTIFICADO CA DEL BROKER MQTT
    private fun crearFabricaTLS(): SSLSocketFactory {
        val certificado = resources.openRawResource(R.raw.emqxsl_ca).use {
            CertificateFactory.getInstance("X.509").generateCertificate(it)
        }
        val almacen = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("emqx-ca", certificado)
        }
        val confianza = TrustManagerFactory.getInstance(
            TrustManagerFactory.getDefaultAlgorithm()
        ).apply { init(almacen) }
        return SSLContext.getInstance("TLS").apply {
            init(null, confianza.trustManagers, null)
        }.socketFactory
    }

    // CONECTAR AL BROKER
    private fun conectarMQTT() {

        if (cerrando ||
            !::mqttClient.isInitialized
        ) return

        if (mqttClient.isConnected) return

        tvConexion.text = "● Conectando..."
        tvConexion.setTextColor(naranja)

        try {

            require(broker.startsWith("ssl://") && mqttUsername.isNotBlank() && mqttPassword.isNotBlank()) {
                "Configuracion MQTT TLS incompleta"
            }
            val opciones = MqttConnectOptions().apply {
                userName = mqttUsername
                password = mqttPassword.toCharArray()
                socketFactory = fabricaTLS
                isHttpsHostnameVerificationEnabled = true

                isAutomaticReconnect = true
                isCleanSession = true
                connectionTimeout = 10
                keepAliveInterval = 30
            }

            mqttClient.connect(
                opciones,
                null,
                object : IMqttActionListener {

                    override fun onSuccess(
                        asyncActionToken: IMqttToken?
                    ) {
                        // Gestionado en connectComplete
                    }

                    override fun onFailure(
                        asyncActionToken: IMqttToken?,
                        exception: Throwable?
                    ) {
                        Log.e("CatFeedTLS", "Error de conexion MQTT TLS", exception)

                        runOnUiThread {

                            if (!cerrando) {

                                gestionarPerdidaConexion()

                                programarReintento()
                            }
                        }
                    }
                }
            )

        } catch (e: Exception) {

            gestionarPerdidaConexion()

            programarReintento()
        }
    }

    // REINTENTAR CONEXION
    private fun programarReintento() {

        handler.removeCallbacks(reintentarConexion)

        if (!cerrando) {

            handler.postDelayed(
                reintentarConexion,
                5000
            )
        }
    }

    // SUSCRIBIRSE A ESTADO, HEARTBEAT Y TELEMETRIA
    private fun suscribirTopicos() {

        if (cerrando ||
            !mqttClient.isConnected
        ) return

        try {

            val topicos = arrayOf(
                topicEstado,
                topicHeartbeat,
                topicTelemetria
            )

            val qos = intArrayOf(0, 0, 0)

            mqttClient.subscribe(
                topicos,
                qos,
                null,
                object : IMqttActionListener {

                    override fun onSuccess(
                        asyncActionToken: IMqttToken?
                    ) {

                        val concedidos =
                            asyncActionToken?.grantedQos

                        if (concedidos == null ||
                            concedidos.size != topicos.size ||
                            concedidos.any { it == 128 }
                        ) {

                            gestionarErrorSuscripcion()
                            return
                        }

                        runOnUiThread {

                            if (!cerrando &&
                                mqttClient.isConnected
                            ) {

                                conexionDisponible = true

                                inicioEsperaHeartbeat =
                                    SystemClock.elapsedRealtime()

                                tvConexion.text =
                                    "● Conectado al broker MQTT"

                                tvConexion.setTextColor(verde)

                                actualizarControles()
                            }
                        }
                    }

                    override fun onFailure(
                        asyncActionToken: IMqttToken?,
                        exception: Throwable?
                    ) {

                        gestionarErrorSuscripcion()
                    }
                }
            )

        } catch (e: Exception) {

            gestionarErrorSuscripcion()
        }
    }

    // ERROR DE SUSCRIPCION
    private fun gestionarErrorSuscripcion() {

        runOnUiThread {

            if (!cerrando) {

                conexionDisponible = false
                alimentadorConectado = false

                tvConexion.text =
                    "● Error de suscripción"

                tvConexion.setTextColor(rojo)

                tvConexionAlimentador.text =
                    "● Sin comunicación con el alimentador"

                tvConexionAlimentador.setTextColor(gris)

                limpiarDatosActuales()

                actualizarControles()

                handler.postDelayed({

                    if (!cerrando &&
                        mqttClient.isConnected &&
                        !conexionDisponible
                    ) {

                        suscribirTopicos()
                    }

                }, 5000)
            }
        }
    }

    // RECIBIR Y VALIDAR TELEMETRIA JSON
    private fun procesarTelemetria(contenido: String) {
        try {
            require(contenido.length <= 512)
            val json = JSONObject(contenido)
            val campos = setOf("distanciaCm", "nivelComida", "estadoSistema",
                "intentos", "tipoEvento")
            require(json.keys().asSequence().toSet() == campos)

            val distancia = if (json.isNull("distanciaCm")) null else {
                val valor = json.get("distanciaCm")
                require(valor is Number)
                valor.toDouble().also { require(it.isFinite() && it in 0.0..400.0) }
            }
            val nivel = json.get("nivelComida")
            val estado = json.get("estadoSistema")
            val evento = json.get("tipoEvento")
            val contador = json.get("intentos")

            require(nivel is String && nivel in setOf("COMIDA SUFICIENTE",
                "POCA COMIDA", "DESCONOCIDO", "ERROR SENSOR"))
            require(estado is String && estado in setOf("ACTIVO", "DETENIDO", "BLOQUEADO"))
            require(evento is String && evento in setOf("LECTURA", "CAMBIO NIVEL",
                "ACTIVACION", "DETENCION", "DISPENSACION", "BLOQUEO SEGURIDAD", "REINICIO"))
            require(contador is Number)
            val intentos = contador.toDouble()
            require(intentos.isFinite() && intentos in 0.0..5.0 && intentos % 1.0 == 0.0)
            require((distancia == null) == (nivel in setOf("DESCONOCIDO", "ERROR SENSOR")))
            if (evento == "BLOQUEO SEGURIDAD") {
                require(estado == "BLOQUEADO" && intentos == 5.0)
            }
            if (evento == "REINICIO") {
                require(estado == "DETENIDO" && intentos == 0.0)
            }
            if (evento == "ACTIVACION") require(estado == "ACTIVO")
            if (evento == "DETENCION") require(estado == "DETENIDO")
            if (evento == "DISPENSACION") require(estado == "ACTIVO" && intentos >= 1.0)

            Log.i(tagTelemetria, "TELEMETRIA VALIDA | Evento: $evento | " +
                    "Distancia: ${distancia?.let { "$it cm" } ?: "Sin lectura"} | " +
                    "Nivel: $nivel | Estado: $estado | Intentos: ${intentos.toInt()}")

            guardarTelemetria(distancia, nivel, estado, intentos.toInt(), evento)
        } catch (e: Exception) {
            Log.w(tagTelemetria, "Telemetria descartada: JSON o datos invalidos")
        }
    }

    // GUARDAR TELEMETRIA VALIDADA EN EL HISTORIAL DEL USUARIO
    private fun guardarTelemetria(
        distancia: Double?,
        nivel: String,
        estado: String,
        intentos: Int,
        evento: String
    ) {
        if (cerrando) return
        val uid = auth.currentUser?.uid ?: return

        val registro = hashMapOf<String, Any?>(
            "distanciaCm" to distancia,
            "nivelComida" to nivel,
            "estadoSistema" to estado,
            "intentos" to intentos,
            "tipoEvento" to evento,
            "fechaHora" to FieldValue.serverTimestamp()
        )

        try {
            val documento = firestore.collection("usuarios")
                .document(uid)
                .collection("historial")
                .document()

            documento.set(registro)
                .addOnSuccessListener {
                    Log.i(tagFirestore, "REGISTRO GUARDADO | Evento: $evento | ID: ${documento.id}")
                }
                .addOnFailureListener { error ->
                    Log.e(tagFirestore, "ERROR AL GUARDAR | Evento: $evento", error)
                }
        } catch (error: Exception) {
            Log.e(tagFirestore, "ERROR AL PREPARAR REGISTRO", error)
        }
    }

    // PROCESAR HEARTBEAT DEL ESP32
    private fun procesarHeartbeat(
        estado: String,
        recibidoEn: Long
    ) {

        // VALIDAR MENSAJE
        if (estado != "ACTIVO" &&
            estado != "DETENIDO" &&
            estado != "BLOQUEADO"
        ) return

        val nuevaConexion = !alimentadorConectado

        ultimoHeartbeat = recibidoEn

        alimentadorConectado = true

        tvConexionAlimentador.text =
            "● Alimentador conectado"

        tvConexionAlimentador.setTextColor(verde)

        // SINCRONIZAR ESTADO REAL
        when (estado) {

            "ACTIVO" -> {

                val estadoAnteriorBloqueado =
                    bloqueoSeguridad

                val estabaDetenido =
                    tvEstadoSistema.text.toString() == "Detenido"

                bloqueoSeguridad = false

                cardAlertaSeguridad.visibility = View.GONE

                if (nuevaConexion ||
                    estadoAnteriorBloqueado ||
                    estabaDetenido
                ) {

                    tvNivelComida.text =
                        "Esperando datos..."

                    tvNivelComida.setTextColor(gris)
                }

                if (tvEstadoSistema.text.toString() !=
                    "Dispensando comida..."
                ) {

                    mostrarSistemaActivo()
                }
            }

            "DETENIDO" -> {

                bloqueoSeguridad = false

                cardAlertaSeguridad.visibility = View.GONE

                mostrarSistemaDetenido()
            }

            "BLOQUEADO" -> {

                mostrarBloqueoSeguridad()
            }
        }

        actualizarControles()
    }

    // ALIMENTADOR DESCONECTADO
    private fun mostrarAlimentadorDesconectado() {

        val estabaConectado = alimentadorConectado

        alimentadorConectado = false

        reinicioPendiente = false

        handler.removeCallbacks(
            tiempoLimiteReinicio
        )

        tvConexionAlimentador.text =
            "● Alimentador desconectado"

        tvConexionAlimentador.setTextColor(rojo)

        limpiarDatosActuales()

        actualizarControles()

        if (estabaConectado) {

            Toast.makeText(
                this,
                "Se perdió la conexión con el alimentador",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // PERDIDA DE CONEXION MQTT
    private fun gestionarPerdidaConexion() {

        conexionDisponible = false
        alimentadorConectado = false
        reinicioPendiente = false

        handler.removeCallbacks(
            tiempoLimiteReinicio
        )

        tvConexion.text =
            "● Reconectando al broker MQTT..."

        tvConexion.setTextColor(naranja)

        tvConexionAlimentador.text =
            "● Sin comunicación con el alimentador"

        tvConexionAlimentador.setTextColor(gris)

        limpiarDatosActuales()

        actualizarControles()
    }

    // LIMPIAR INFORMACION DESACTUALIZADA
    private fun limpiarDatosActuales() {

        tvNivelComida.text =
            "Sin datos actuales"

        tvNivelComida.setTextColor(gris)

        tvEstadoSistema.text =
            "Desconocido"

        tvEstadoSistema.setTextColor(gris)

        // El estado real se recuperara
        // con el siguiente Heartbeat.
        cardAlertaSeguridad.visibility = View.GONE
    }

    // INTERPRETAR MENSAJES DEL ALIMENTADOR
    private fun actualizarEstado(estado: String) {

        when (estado) {

            "COMIDA SUFICIENTE" -> {

                if (!bloqueoSeguridad) {

                    tvNivelComida.text =
                        "Comida suficiente"

                    tvNivelComida.setTextColor(verde)

                    mostrarSistemaActivo()
                }
            }

            "POCA COMIDA" -> {

                if (!bloqueoSeguridad) {

                    tvNivelComida.text =
                        "Poca comida"

                    tvNivelComida.setTextColor(rojo)

                    mostrarSistemaActivo()
                }
            }

            "SISTEMA ACTIVADO" -> {

                if (!bloqueoSeguridad) {

                    mostrarSistemaActivo()

                    tvNivelComida.text =
                        "Esperando datos..."

                    tvNivelComida.setTextColor(gris)
                }
            }

            "SISTEMA DETENIDO" -> {

                if (!bloqueoSeguridad) {

                    mostrarSistemaDetenido()
                }
            }

            "DISPENSANDO" -> {

                if (!bloqueoSeguridad) {

                    tvEstadoSistema.text =
                        "Dispensando comida..."

                    tvEstadoSistema.setTextColor(naranja)
                }
            }

            "COMPUERTA CERRADA" -> {

                if (!bloqueoSeguridad) {

                    mostrarSistemaActivo()
                }
            }

            "ERROR SENSOR" -> {

                if (!bloqueoSeguridad) {

                    tvNivelComida.text =
                        "Error del sensor"

                    tvNivelComida.setTextColor(rojo)
                }
            }

            "BLOQUEO SEGURIDAD" -> {

                mostrarBloqueoSeguridad()
            }

            "SISTEMA REINICIADO" -> {

                reiniciarEstadoSistema()
            }
        }

        actualizarControles()
    }

    // MOSTRAR SISTEMA ACTIVO
    private fun mostrarSistemaActivo() {

        tvEstadoSistema.text = "Activo"

        tvEstadoSistema.setTextColor(verde)
    }

    // MOSTRAR SISTEMA DETENIDO
    private fun mostrarSistemaDetenido() {

        tvEstadoSistema.text = "Detenido"

        tvEstadoSistema.setTextColor(rojo)

        tvNivelComida.text = "Monitoreo detenido"

        tvNivelComida.setTextColor(gris)
    }

    // MOSTRAR BLOQUEO DE SEGURIDAD
    private fun mostrarBloqueoSeguridad() {

        val nuevoBloqueo = !bloqueoSeguridad

        bloqueoSeguridad = true

        cardAlertaSeguridad.visibility = View.VISIBLE

        tvEstadoSistema.text =
            "Bloqueado por seguridad"

        tvEstadoSistema.setTextColor(rojo)

        tvNivelComida.text =
            "Última lectura: poca comida"

        tvNivelComida.setTextColor(rojo)

        actualizarControles()

        if (nuevoBloqueo) {

            Toast.makeText(
                this,
                "Alerta: máximo de 5 intentos alcanzado",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // CONFIRMAR REINICIO
    private fun confirmarReinicio() {

        if (!conexionDisponible ||
            !alimentadorConectado ||
            reinicioPendiente
        ) return

        AlertDialog.Builder(this)

            .setTitle("Reiniciar sistema")

            .setMessage(
                "Antes de reiniciar, comprueba que el " +
                        "depósito tenga comida y que no exista " +
                        "un atasco.\n\n" +
                        "El contador volverá a cero y el " +
                        "alimentador permanecerá detenido hasta " +
                        "que lo actives nuevamente."
            )

            .setNegativeButton("Cancelar", null)

            .setPositiveButton("Reiniciar") { _, _ ->

                reinicioPendiente = true

                actualizarControles()

                handler.removeCallbacks(
                    tiempoLimiteReinicio
                )

                handler.postDelayed(
                    tiempoLimiteReinicio,
                    10000
                )

                enviarComando("REINICIAR")
            }

            .show()
    }

    // CONFIRMACION DEL REINICIO
    private fun reiniciarEstadoSistema() {

        bloqueoSeguridad = false
        reinicioPendiente = false

        handler.removeCallbacks(
            tiempoLimiteReinicio
        )

        cardAlertaSeguridad.visibility = View.GONE

        mostrarSistemaDetenido()

        actualizarControles()

        Toast.makeText(
            this,
            "Sistema reiniciado. Presiona Activar para continuar.",
            Toast.LENGTH_LONG
        ).show()
    }

    // ACTUALIZAR DISPONIBILIDAD DE BOTONES
    private fun actualizarControles() {

        val comunicacionActiva =
            conexionDisponible &&
                    alimentadorConectado

        btnActivar.isEnabled =
            comunicacionActiva &&
                    !bloqueoSeguridad &&
                    !reinicioPendiente

        btnDetener.isEnabled =
            comunicacionActiva

        btnReiniciar.isEnabled =
            comunicacionActiva &&
                    !reinicioPendiente

        // APARIENCIA DE LOS BOTONES
        btnActivar.alpha =
            if (btnActivar.isEnabled) 1.0f else 0.45f

        btnDetener.alpha =
            if (btnDetener.isEnabled) 1.0f else 0.45f

        btnReiniciar.alpha =
            if (btnReiniciar.isEnabled) 1.0f else 0.45f
    }

    // ENVIAR COMANDOS MQTT
    private fun enviarComando(comando: String) {

        if (!::mqttClient.isInitialized ||
            !mqttClient.isConnected ||
            !conexionDisponible ||
            !alimentadorConectado ||
            SystemClock.elapsedRealtime() -
            ultimoHeartbeat >= tiempoLimiteHeartbeat
        ) {

            gestionarErrorEnvio(
                comando,
                "No hay comunicación con el alimentador"
            )

            return
        }

        if (comando == "ACTIVAR" &&
            bloqueoSeguridad
        ) return

        try {

            val mensaje = MqttMessage(
                comando.toByteArray(Charsets.UTF_8)
            )

            mensaje.qos = 0
            mensaje.isRetained = false

            mqttClient.publish(
                topicControl,
                mensaje,
                null,
                object : IMqttActionListener {

                    override fun onSuccess(
                        asyncActionToken: IMqttToken?
                    ) {

                        runOnUiThread {

                            if (!cerrando) {

                                Toast.makeText(
                                    this@DashboardActivity,
                                    "Orden enviada: $comando",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }

                    override fun onFailure(
                        asyncActionToken: IMqttToken?,
                        exception: Throwable?
                    ) {

                        runOnUiThread {

                            if (!cerrando) {

                                gestionarErrorEnvio(
                                    comando,
                                    "Error al enviar la orden"
                                )
                            }
                        }
                    }
                }
            )

        } catch (e: Exception) {

            gestionarErrorEnvio(
                comando,
                "Error al enviar la orden"
            )
        }
    }

    // GESTIONAR ERROR DE ENVIO
    private fun gestionarErrorEnvio(
        comando: String,
        mensaje: String
    ) {

        if (comando == "REINICIAR") {

            reinicioPendiente = false

            handler.removeCallbacks(
                tiempoLimiteReinicio
            )

            actualizarControles()
        }

        Toast.makeText(
            this,
            mensaje,
            Toast.LENGTH_SHORT
        ).show()
    }

    // DESCONECTAR MQTT
    private fun desconectarMQTT() {

        if (cerrando) return

        cerrando = true

        handler.removeCallbacksAndMessages(null)

        if (::mqttClient.isInitialized) {

            val cliente = mqttClient

            Thread {

                try {

                    cliente.disconnectForcibly()

                } catch (_: Exception) {
                }

                try {

                    cliente.close(true)

                } catch (_: Exception) {
                }

            }.start()
        }
    }

    // REGRESAR AL LOGIN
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

    override fun onDestroy() {

        desconectarMQTT()

        super.onDestroy()
    }
}
