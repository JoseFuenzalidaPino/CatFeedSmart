package com.example.catfeedsmart

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest

class RegisterActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_register)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }

        // Inicializar Firebase
        auth = FirebaseAuth.getInstance()

        // Vincular los elementos de la pantalla
        val etNombre = findViewById<EditText>(R.id.etNombre)
        val etCorreo = findViewById<EditText>(R.id.etCorreoRegistro)
        val etContrasena = findViewById<EditText>(R.id.etContrasenaRegistro)
        val etConfirmar = findViewById<EditText>(R.id.etConfirmarContrasena)

        val btnRegistrarse = findViewById<Button>(R.id.btnRegistrarse)
        val tvVolverLogin = findViewById<TextView>(R.id.tvVolverLogin)

        // Boton registrarse
        btnRegistrarse.setOnClickListener {

            val nombre = etNombre.text.toString().trim()
            val correo = etCorreo.text.toString().trim()
            val contrasena = etContrasena.text.toString()
            val confirmar = etConfirmar.text.toString()

            // Validar campos vacios
            if (nombre.isEmpty() || correo.isEmpty() ||
                contrasena.isEmpty() || confirmar.isEmpty()) {

                Toast.makeText(
                    this,
                    "Completa todos los campos",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            // Validar correo electronico
            if (!Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {

                etCorreo.error = "Ingresa un correo válido"
                return@setOnClickListener
            }

            // Validar longitud de contrasena
            if (contrasena.length < 6) {

                etContrasena.error = "Mínimo 6 caracteres"
                return@setOnClickListener
            }

            // Validar coincidencia de contrasenas
            if (contrasena != confirmar) {

                etConfirmar.error = "Las contraseñas no coinciden"
                return@setOnClickListener
            }

            btnRegistrarse.isEnabled = false

            registrarUsuario(nombre, correo, contrasena)
        }

        // Volver al inicio de sesion
        tvVolverLogin.setOnClickListener {
            finish()
        }
    }

    private fun registrarUsuario(
        nombre: String,
        correo: String,
        contrasena: String
    ) {

        auth.createUserWithEmailAndPassword(correo, contrasena)
            .addOnCompleteListener(this) { tarea ->

                if (tarea.isSuccessful) {

                    val usuario = auth.currentUser

                    val perfil = UserProfileChangeRequest.Builder()
                        .setDisplayName(nombre)
                        .build()

                    if (usuario != null) {

                        usuario.updateProfile(perfil)
                            .addOnCompleteListener(this) { actualizacion ->

                                val mensaje = if (actualizacion.isSuccessful) {
                                    "Cuenta creada correctamente"
                                } else {
                                    "Cuenta creada, pero no se pudo guardar el nombre"
                                }

                                Toast.makeText(
                                    this,
                                    mensaje,
                                    Toast.LENGTH_LONG
                                ).show()

                                val intent = Intent(
                                    this,
                                    DashboardActivity::class.java
                                )

                                intent.flags =
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_CLEAR_TASK

                                startActivity(intent)
                                finish()
                            }

                    } else {
                        findViewById<Button>(R.id.btnRegistrarse).isEnabled = true

                        Toast.makeText(
                            this,
                            "No se pudo recuperar la sesión",
                            Toast.LENGTH_LONG
                        ).show()
                    }

                } else {

                    findViewById<Button>(R.id.btnRegistrarse).isEnabled = true

                    Toast.makeText(
                        this,
                        "Error al registrar: ${tarea.exception?.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }
}
