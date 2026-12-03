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
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.CustomCredential
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var credentialManager: CredentialManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Inicializar Firebase Authentication
        auth = FirebaseAuth.getInstance()

        // Comprobar si existe una sesion activa
        if (auth.currentUser != null) {
            abrirDashboard()
            return
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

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

        // Inicializar Credential Manager
        credentialManager = CredentialManager.create(this)

        // Vincular elementos de la pantalla
        val etCorreo = findViewById<EditText>(R.id.etCorreo)
        val etContrasena = findViewById<EditText>(R.id.etContrasena)

        val btnIniciarSesion =
            findViewById<Button>(R.id.btnIniciarSesion)

        val btnGoogle =
            findViewById<Button>(R.id.btnGoogle)

        val tvRegistrarse =
            findViewById<TextView>(R.id.tvRegistrarse)

        // Inicio de sesion con correo y contrasena
        btnIniciarSesion.setOnClickListener {

            val correo = etCorreo.text.toString().trim()
            val contrasena = etContrasena.text.toString()

            if (correo.isEmpty() || contrasena.isEmpty()) {

                Toast.makeText(
                    this,
                    "Completa todos los campos",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {

                etCorreo.error = "Ingresa un correo válido"
                return@setOnClickListener
            }

            iniciarSesionCorreo(correo, contrasena)
        }

        // Inicio de sesion con Google
        btnGoogle.setOnClickListener {
            iniciarSesionGoogle()
        }

        // Abrir pantalla de registro
        tvRegistrarse.setOnClickListener {

            val intent = Intent(
                this,
                RegisterActivity::class.java
            )

            startActivity(intent)
        }
    }

    // Funcion para iniciar sesion con correo
    private fun iniciarSesionCorreo(
        correo: String,
        contrasena: String
    ) {

        cambiarEstadoBotones(false)

        auth.signInWithEmailAndPassword(correo, contrasena)
            .addOnCompleteListener(this) { tarea ->

                if (tarea.isSuccessful) {

                    val usuario = auth.currentUser

                    Toast.makeText(
                        this,
                        "Bienvenido, ${usuario?.displayName ?: "usuario"}",
                        Toast.LENGTH_LONG
                    ).show()

                    abrirDashboard()

                } else {

                    cambiarEstadoBotones(true)

                    Toast.makeText(
                        this,
                        "No se pudo iniciar sesión. Verifica tus credenciales y conexión a internet.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    // Funcion para iniciar sesion con Google
    private fun iniciarSesionGoogle() {

        cambiarEstadoBotones(false)

        val googleOption = GetSignInWithGoogleOption.Builder(
            getString(R.string.default_web_client_id)
        ).build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        lifecycleScope.launch {

            try {

                val resultado = credentialManager.getCredential(
                    context = this@MainActivity,
                    request = request
                )

                val credencial = resultado.credential

                if (credencial is CustomCredential &&
                    credencial.type ==
                    GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {

                    val googleCredential =
                        GoogleIdTokenCredential.createFrom(
                            credencial.data
                        )

                    autenticarConFirebase(googleCredential.idToken)

                } else {

                    cambiarEstadoBotones(true)

                    Toast.makeText(
                        this@MainActivity,
                        "Credencial no reconocida",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: GetCredentialException) {

                cambiarEstadoBotones(true)

                Toast.makeText(
                    this@MainActivity,
                    "No se pudo iniciar sesión con Google",
                    Toast.LENGTH_LONG
                ).show()

            } catch (e: Exception) {

                cambiarEstadoBotones(true)

                Toast.makeText(
                    this@MainActivity,
                    "Error: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Autenticar cuenta de Google con Firebase
    private fun autenticarConFirebase(idToken: String) {

        val credencial = GoogleAuthProvider.getCredential(
            idToken,
            null
        )

        auth.signInWithCredential(credencial)
            .addOnCompleteListener(this) { tarea ->

                if (tarea.isSuccessful) {

                    val usuario = auth.currentUser

                    Toast.makeText(
                        this,
                        "Bienvenido, ${usuario?.displayName ?: "usuario"}",
                        Toast.LENGTH_LONG
                    ).show()

                    abrirDashboard()

                } else {

                    cambiarEstadoBotones(true)

                    Toast.makeText(
                        this,
                        "Error de autenticación con Google",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    // Evitar solicitudes simultaneas de autenticacion
    private fun cambiarEstadoBotones(habilitados: Boolean) {

        findViewById<Button>(
            R.id.btnIniciarSesion
        ).isEnabled = habilitados

        findViewById<Button>(
            R.id.btnGoogle
        ).isEnabled = habilitados

        findViewById<TextView>(
            R.id.tvRegistrarse
        ).isEnabled = habilitados
    }

    // Funcion para abrir el panel principal
    private fun abrirDashboard() {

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
}
