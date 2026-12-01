package com.blockcall

import android.content.Context
import android.os.Build
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/**
 * Por cuál SIM entró una llamada, para los teléfonos con dos SIM. Sin permisos extra: si el sistema
 * no deja averiguarlo, la llamada simplemente se guarda sin SIM.
 */
object Sim {

    /** [slot] empieza en 1 (SIM 1, SIM 2); [label] es el nombre que muestra el sistema (p. ej. el operador). */
    data class Info(val slot: Int, val label: String?)

    fun of(context: Context, handle: PhoneAccountHandle?): Info? {
        if (handle == null) return null
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        val modems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) telephony.activeModemCount else telephony.phoneCount
        if (modems < 2) return null // Con una sola SIM no aporta nada.

        val subId = subscriptionOf(telephony, handle) ?: return null
        val slot = SubscriptionManager.getSlotIndex(subId)
        if (slot < 0) return null
        // Nombre a mostrar: el de la cuenta del sistema o, si no lo da, el operador de esa SIM.
        val label = try {
            context.getSystemService(TelecomManager::class.java)?.getPhoneAccount(handle)?.label?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: telephony.createForSubscriptionId(subId).simOperatorName
        } catch (_: SecurityException) {
            null
        }
        return Info(slot + 1, label?.trim()?.takeIf { it.isNotEmpty() })
    }

    private fun subscriptionOf(telephony: TelephonyManager, handle: PhoneAccountHandle): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val id = telephony.getSubscriptionId(handle)
                if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID) return id
            } catch (_: SecurityException) {
                // Algunos sistemas piden permiso del teléfono: se prueba con el id de la cuenta.
            }
        }
        // La cuenta de telefonía suele usar el número de suscripción como id (en otros, el ICCID: no sirve).
        return handle.id.toIntOrNull()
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
