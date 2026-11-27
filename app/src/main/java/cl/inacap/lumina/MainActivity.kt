package cl.inacap.lumina

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import cl.inacap.lumina.ui.LuminaApp
import cl.inacap.lumina.ui.theme.LuminaTheme

class MainActivity : ComponentActivity() {
    private val model: LuminaModel by viewModels()
    private val permission = "android.permission.ACCESS_LOCAL_NETWORK"
    private var foreground = false
    private val pedirRed = registerForActivityResult(ActivityResultContracts.RequestPermission()) { actualizarRed() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model.iniciar(HertzbenchRequest.from(intent))
        setContent { LuminaTheme { LuminaApp(model) { pedirRed.launch(permission) } } }
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        actualizarRed()
    }

    override fun onResume() {
        super.onResume()
        actualizarRed()
    }

    override fun onStop() {
        foreground = false
        actualizarRed()
        super.onStop()
    }

    private fun actualizarRed() {
        model.disponibilidad(foreground, Build.VERSION.SDK_INT < 37 || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
    }
}
