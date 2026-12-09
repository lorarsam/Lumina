package cl.inacap.lumina.ui

import android.util.Patterns
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cl.inacap.lumina.LuminaUi
import cl.inacap.lumina.R
import cl.inacap.lumina.data.AccesoLocal

@Composable
internal fun Portada(entrar: () -> Unit, registrar: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lumina_atardecer), contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        val fondo = MaterialTheme.colorScheme.background
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to fondo.copy(alpha = .25f), .34f to Color.Transparent,
            .54f to fondo.copy(alpha = .42f), .77f to fondo.copy(alpha = .63f), 1f to fondo)))
        ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
            Spacer(Modifier.weight(1.2f))
            Marca(88.dp, Modifier.align(Alignment.CenterHorizontally))
            Subtexto(stringResource(R.string.welcome_tagline), Modifier.align(Alignment.CenterHorizontally).widthIn(max = 240.dp), centrado = true)
            Spacer(Modifier.weight(1f))
            Accion(R.string.auth_sign_in, tocar = entrar)
            Accion(R.string.auth_register, contorno = true, tocar = registrar)
        }
    }
}

@Composable
internal fun FormularioAcceso(ui: LuminaUi, registro: Boolean, volver: () -> Unit, alternar: () -> Unit,
                             recuperar: () -> Unit, enviar: (String, String, Boolean, String?) -> Unit) {
    var usuario by rememberSaveable { mutableStateOf("") }
    var nombre by rememberSaveable { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var confirmar by remember { mutableStateOf("") }
    var recordar by rememberSaveable { mutableStateOf(false) }
    var intento by rememberSaveable { mutableStateOf(false) }
    val correoValido = Patterns.EMAIL_ADDRESS.matcher(usuario.trim()).matches() && usuario.trim().length <= AccesoLocal.LIMITE_USUARIO
    val claveValida = clave.length in AccesoLocal.RANGO_CLAVE
    val disponible = registro == ui.nuevaCuenta
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(volver = volver)
        Marca(54.dp, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(2.dp))
        Titulo(stringResource(if (registro) R.string.auth_register else R.string.auth_sign_in))
        Subtexto(stringResource(if (registro) R.string.auth_register_help else R.string.auth_sign_in_help))
        if (!disponible) {
            TarjetaLumina { Subtexto(stringResource(if (registro) R.string.auth_existing_account else R.string.auth_missing_account)) }
            Accion(if (registro) R.string.auth_sign_in else R.string.auth_register, tocar = alternar)
            return@ColumnaPantalla
        }
        if (registro) CampoLumina(nombre, { nombre = it.take(AccesoLocal.LIMITE_USUARIO) }, R.string.auth_name, PanelGlyph.Account)
        CampoLumina(usuario, { usuario = it.take(AccesoLocal.LIMITE_USUARIO) },
            if (registro) R.string.auth_email else R.string.auth_identifier, PanelGlyph.Mail, KeyboardType.Email,
            error = registro && intento && !correoValido,
            ayuda = if (registro && intento && !correoValido) stringResource(R.string.auth_invalid_email) else null)
        CampoLumina(clave, { clave = it }, R.string.auth_password, PanelGlyph.Lock, KeyboardType.Password,
            secreto = true, error = registro && intento && !claveValida,
            ayuda = if (registro) stringResource(R.string.auth_password_hint, AccesoLocal.RANGO_CLAVE.first, AccesoLocal.RANGO_CLAVE.last) else null)
        if (registro) {
            CampoLumina(confirmar, { confirmar = it }, R.string.auth_confirm_password, PanelGlyph.Lock,
                KeyboardType.Password, secreto = true, error = intento && confirmar != clave,
                ayuda = if (intento && confirmar != clave) stringResource(R.string.auth_password_mismatch) else null)
            Subtexto(stringResource(R.string.auth_local_notice))
        } else {
            Row(Modifier.fillMaxWidth().toggleable(recordar, role = Role.Checkbox, onValueChange = { recordar = it })
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(recordar, onCheckedChange = null, modifier = Modifier.padding(horizontal = 8.dp))
                Text(stringResource(R.string.auth_remember))
            }
            TextButton(onClick = recuperar, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.auth_forgot))
            }
        }
        ui.mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(4.dp))
        Accion(if (registro) R.string.auth_register else R.string.auth_enter,
            habilitada = !ui.ocupado && usuario.isNotBlank() && clave.isNotEmpty() && (!registro || nombre.isNotBlank())) {
            intento = true
            if (!registro || (correoValido && claveValida && clave == confirmar)) {
                enviar(usuario.trim(), clave, recordar, nombre.trim().takeIf { registro })
            }
        }
        TextButton(onClick = alternar, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(if (registro) R.string.auth_go_to_login else R.string.auth_go_to_registration))
        }
    }
}

@Composable
internal fun RecuperarAcceso(volver: () -> Unit) {
    ColumnaPantalla(Modifier.fillMaxSize().safeDrawingPadding()) {
        Cabecera(volver = volver)
        IconoPanel(PanelGlyph.Sunrise, MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.CenterHorizontally).size(58.dp))
        Titulo(stringResource(R.string.auth_recovery))
        Subtexto(stringResource(R.string.auth_recovery_help))
        Accion(R.string.auth_back_to_login, tocar = volver)
        Spacer(Modifier.weight(1f))
        Halo(PanelGlyph.Mail, Modifier.align(Alignment.CenterHorizontally), 132.dp)
        Spacer(Modifier.weight(1f))
    }
}
