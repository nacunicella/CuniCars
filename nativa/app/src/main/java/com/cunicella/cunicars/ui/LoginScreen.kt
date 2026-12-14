package com.cunicella.cunicars.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cunicella.cunicars.data.Phase

@Composable
fun LoginScreen(state: Phase.Login, onLogin: (url: String, email: String, password: String) -> Unit) {
    var email by rememberSaveable { mutableStateOf(state.email) }
    var password by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf(state.url.removePrefix("https://").trimEnd('/')) }
    var show by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val sc = LocalStateColors.current
    val submit = { if (!state.busy) onLogin(url, email, password) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(56.dp))
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2949C9)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.DirectionsCar, null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text("CuniCars", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text("Dónde están los autos de la familia", color = sc.muted, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        FieldLabel("Email")
        OutlinedTextField(
            email, { email = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            colors = fieldColors(),
        )
        FieldLabel("Contraseña")
        OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { submit() }),
            trailingIcon = {
                IconButton({ show = !show }) {
                    Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (show) "Ocultar" else "Mostrar", tint = sc.muted)
                }
            },
            colors = fieldColors(),
        )
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp) }
        Spacer(Modifier.height(4.dp))
        if (state.busy) Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
        else BigButton("Entrar", onClick = submit)
        Text("La app recuerda la sesión: no hace falta volver a poner la contraseña.", color = sc.muted, fontSize = 12.5.sp)
        TextButton({ advanced = !advanced }) { Text(if (advanced) "Ocultar servidor" else "Cambiar servidor", fontSize = 13.sp) }
        if (advanced) {
            FieldLabel("Servidor")
            OutlinedTextField(
                url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), colors = fieldColors(),
                supportingText = { Text("Por ejemplo rastreo.cunicella.com o http://192.168.8.50:8082 en casa", color = sc.muted) },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)
