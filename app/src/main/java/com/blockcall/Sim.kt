package com.blockcall

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/**
 * Por cuál SIM entró una llamada, en teléfonos con dos SIM.
 *
 * Android no le dice a la app de filtro por cuál SIM llega la llamada (Call.Details.accountHandle llega
 * vacío). Pero mientras se filtra, la llamada ya está sonando en la SIM que la recibe: con el permiso
 * «Teléfono» se pregunta qué SIM está sonando. Es opcional (ajuste «Mostrar la SIM»); sin él, nada.
 */
object Sim {

    /** [slot] empieza en 1 (SIM 1, SIM 2); [label] es el nombre de la SIM en los ajustes (o su operador). */
    data class Info(val slot: Int, val label: String?)

    /** ¿El teléfono admite dos SIM? Si no, el ajuste ni se muestra. */
    fun isDualSim(context: Context): Boolean {
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        val modems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) telephony.activeModemCount else telephony.phoneCount
        return modems > 1
    }

    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    /**
     * La SIM que está sonando ahora mismo. Hay que llamarla antes de responder a la llamada: al rechazarla,
     * deja de sonar. Null si no hay permiso, si hay una sola SIM o si no se puede saber con certeza.
     */
    fun ringing(context: Context): Info? {
        if (!hasPermission(context)) return null
        val subscriptions = context.getSystemService(SubscriptionManager::class.java) ?: return null
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return null
        val active = try {
            subscriptions.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            return null
        }
        if (active.size < 2) return null // Con una sola SIM no aporta nada.

        val ringing = active.filter { info ->
            val forSim = telephony.createForSubscriptionId(info.subscriptionId)
            @Suppress("DEPRECATION")
            val state = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) forSim.callStateForSubscription else forSim.callState
            state == TelephonyManager.CALL_STATE_RINGING
        }
        val info = ringing.singleOrNull() ?: return null
        // El nombre que el usuario le dio a la SIM en los ajustes; si no tiene, el operador.
        val label = listOf(info.displayName, info.carrierName).firstNotNullOfOrNull { name ->
            name?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }
        return Info(info.simSlotIndex + 1, label)
    }

    /** "SIM 2 · Claro", o null si la llamada no tiene SIM guardada. */
    fun describe(context: Context, call: BlockedCall): String? {
        val slot = call.sim ?: return null
        return if (call.simLabel != null) {
            context.getString(R.string.sim_tag_label, slot, call.simLabel)
        } else {
            context.getString(R.string.sim_tag, slot)
        }
    }
}
