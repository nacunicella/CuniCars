package com.cunicella.cunicars.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cunicella.cunicars.BuildConfig
import com.cunicella.cunicars.core.LinkState
import com.cunicella.cunicars.core.Tone
import com.cunicella.cunicars.core.User
import com.cunicella.cunicars.data.AppViewModel
import com.cunicella.cunicars.data.ModePref

@Composable
internal fun linkPill(link: LinkState) = when (link) {
    LinkState.LIVE -> Pill("En vivo", Tone.ON.fg(), Tone.ON.bg())
    LinkState.CONNECTING -> Pill("Conectando", Tone.MUTED.fg(), Tone.MUTED.bg())
    LinkState.RETRYING -> Pill("Reconectando", Tone.WARN.fg(), Tone.WARN.bg())
}

@Composable
fun SettingsContent(vm: AppViewModel, user: User, mode: ModePref, link: LinkState, simple: Boolean) {
    val sc = LocalStateColors.current
    var confirmOut by remember { mutableStateOf(false) }
    val big = if (simple) 17.sp else 15.sp
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ListCard(2) { i ->
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (i == 0) {
                        Text(user.shortName, fontSize = big, fontWeight = FontWeight.SemiBold)
                        Text(user.email, color = sc.muted, fontSize = 12.5.sp)
                    } else {
                        Text("Servidor", fontSize = big, fontWeight = FontWeight.SemiBold)
                        Text(vm.serverUrl.removePrefix("https://"), color = sc.muted, fontSize = 12.5.sp, fontFamily = Mono)
                    }
                }
                if (i == 1) linkPill(link)
            }
        }
        FieldLabel("Cómo se ve la app")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Automático", mode == ModePref.AUTO) { vm.setMode(ModePref.AUTO) }
            Chip("Simple", mode == ModePref.SIMPLE) { vm.setMode(ModePref.SIMPLE) }
            Chip("Completo", mode == ModePref.FULL) { vm.setMode(ModePref.FULL) }
        }
        Text(
            "Automático: simple para quien no administra, completo para quien administra. " +
                "Para dejar a alguien siempre en simple, en Traccar ponele el atributo cunicars.simple = true.",
            color = sc.muted, fontSize = 12.5.sp,
        )
        OutlinedButton({ vm.refresh() }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)) { Text("Actualizar ahora", fontSize = big) }
        OutlinedButton(
            { confirmOut = true }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("Cerrar sesión", fontSize = big) }
        Text("CuniCars ${BuildConfig.VERSION_NAME}", color = sc.muted, fontSize = 12.sp, fontFamily = Mono)
    }
    if (confirmOut) Confirm("Cerrar sesión", "Vas a tener que volver a poner email y contraseña.", "Cerrar sesión",
        onConfirm = { confirmOut = false; vm.logout() }, onDismiss = { confirmOut = false })
}

@Composable
fun SettingsScreen(vm: AppViewModel, user: User, mode: ModePref, link: LinkState) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SettingsContent(vm, user, mode, link, simple = false)
    }
}
