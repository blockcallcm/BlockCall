package com.blockcall.ui

import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAddAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blockcall.AllowedNumber
import com.blockcall.BlockedCall
import com.blockcall.R
import com.blockcall.Sim
import com.blockcall.Store
import java.util.Calendar

@Composable
fun AllowedScreen(store: Store, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val allowed by store.allowed.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }

    // El selector del sistema devuelve el teléfono elegido; leemos número y nombre.
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        context.contentResolver.query(uri, arrayOf(Phone.NUMBER, Phone.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) store.addAllowed(it.getString(0).orEmpty(), it.getString(1).orEmpty())
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(stringResource(R.string.tab_allowed), stringResource(R.string.allowed_subtitle))
            if (allowed.isEmpty()) {
                EmptyState(Icons.Rounded.GppGood, stringResource(R.string.allowed_empty_title), stringResource(R.string.allowed_empty_body))
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 168.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(allowed, key = { it.number }) { item ->
                        Row(itemModifier(), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(item.name, item.number)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(item.name.ifBlank { item.number }, fontWeight = FontWeight.SemiBold)
                                if (item.name.isNotBlank()) {
                                    Text(item.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { store.removeAllowed(item.number) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.action_remove))
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(20.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExtendedFloatingActionButton(
                onClick = { pickContact.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) },
                icon = { Icon(Icons.Rounded.Contacts, contentDescription = null) },
                text = { Text(stringResource(R.string.action_from_contacts)) },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            )
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.action_add_number)) },
            )
        }
    }

    if (adding) {
        AddNumberDialog(
            onDismiss = { adding = false },
            onConfirm = { number, name ->
                store.addAllowed(number, name)
                adding = false
            },
        )
    }
}

@Composable
fun BlockedScreen(store: Store, modifier: Modifier = Modifier) {
    val log by store.log.collectAsStateWithLifecycle()
    val allowed by store.allowed.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        Header(stringResource(R.string.tab_blocked), stringResource(R.string.blocked_subtitle)) {
            if (log.isNotEmpty()) {
                IconButton(onClick = store::clearLog) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.action_clear_history))
                }
            }
        }
        if (log.isEmpty()) {
            EmptyState(Icons.Rounded.PhoneDisabled, stringResource(R.string.blocked_empty_title), stringResource(R.string.blocked_empty_body))
        } else {
            // Agrupadas por día ("Hoy", "Ayer", fecha), conservando el orden del historial.
            val days = remember(log) { log.groupBy { dayKey(it.time) } }
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                days.forEach { (day, calls) ->
                    item(key = "day$day") { DayHeader(dayLabel(calls.first().time)) }
                    items(calls) { call -> BlockedRow(store, call, allowed) }
                }
            }
        }
    }
}

@Composable
private fun BlockedRow(store: Store, call: BlockedCall, allowed: List<AllowedNumber>) {
    val context = LocalContext.current
    val hidden = call.number == Store.HIDDEN
    val isAllowed = !hidden && allowed.any { it.number == call.number }
    Row(itemModifier(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(
            when {
                call.silenced -> Icons.AutoMirrored.Rounded.VolumeOff
                hidden -> Icons.Rounded.VisibilityOff
                else -> Icons.Rounded.PhoneDisabled
            },
            silenced = call.silenced,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(if (hidden) stringResource(R.string.hidden_number) else call.number, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    DateUtils.formatDateTime(context, call.time, DateUtils.FORMAT_SHOW_TIME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (call.silenced) {
                    Text(
                        " · " + stringResource(R.string.silenced_tag),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                    )
                }
            }
            // Por cuál SIM entró (teléfonos con dos SIM), en su propia línea para no cortarse.
            Sim.describe(context, call)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!hidden && !isAllowed) {
            TextButton(onClick = { store.addAllowed(call.number, "") }) {
                Icon(Icons.Rounded.PersonAddAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.action_allow))
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action()
    }
}

@Composable
private fun itemModifier() = Modifier
    .fillMaxWidth()
    .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
    .padding(horizontal = 14.dp, vertical = 12.dp)

@Composable
private fun Avatar(name: String, seed: String) {
    // Cada persona con un color estable del tema, para distinguirlas de un vistazo.
    val colors = MaterialTheme.colorScheme
    val (bg, fg) = listOf(
        colors.primaryContainer to colors.onPrimaryContainer,
        colors.secondaryContainer to colors.onSecondaryContainer,
        colors.tertiaryContainer to colors.onTertiaryContainer,
    )[Math.floorMod(seed.hashCode(), 3)]
    Box(
        Modifier.size(42.dp).background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val initial = name.firstOrNull { it.isLetter() }
        if (initial != null) {
            Text(initial.uppercase(), color = fg, fontWeight = FontWeight.Bold)
        } else {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = fg)
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, silenced: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(42.dp).background(if (silenced) colors.tertiaryContainer else colors.errorContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (silenced) colors.onTertiaryContainer else colors.onErrorContainer, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun DayHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp),
    )
}

private fun dayKey(time: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = time }
    return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
}

@Composable
private fun dayLabel(time: Long): String = when {
    DateUtils.isToday(time) -> stringResource(R.string.day_today)
    DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.day_yesterday)
    else -> DateUtils.formatDateTime(
        LocalContext.current,
        time,
        DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
    )
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, body: String) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Card(shape = CircleShape, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(24.dp).size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AddNumberDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var number by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    val valid = number.count { it.isDigit() } >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_number)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { v -> number = v.filter { it.isDigit() || it in "+ -()" } },
                    label = { Text(stringResource(R.string.field_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(number, name) }, enabled = valid) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
