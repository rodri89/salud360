package com.salud360.core.data.odontologia

/** Espera sin cambios antes del aviso de guardado (RF-8b). */
const val ESPERA_AVISO_GUARDADO_MS = 2_000L

/**
 * Cuándo mostrar el aviso breve de guardado de «Alerta Médica» y «Odontograma» (spec 101, RF-8b, RF-8c, DW-7). Puro: no
 * tiene reloj, cada llamada recibe «ahora» en ms. Una tanda empieza con un cambio y termina con el aviso, que sale una sola
 * vez: cuando hay un guardado confirmado posterior al último cambio y pasaron [ESPERA_AVISO_GUARDADO_MS] sin cambios. Sin
 * cambios no hay tanda (abrir o cerrar la sección no avisa); una falla cancela el aviso de la tanda hasta el próximo cambio.
 */
class AvisoDeGuardado {
    private var ultimoCambio: Long? = null
    private var guardado = false
    private var fallo = false

    fun alCambiar(ahoraMs: Long) {
        ultimoCambio = ahoraMs
        guardado = false
        fallo = false
    }

    fun alConfirmarGuardado(ahoraMs: Long) {
        val cambio = ultimoCambio ?: return
        if (ahoraMs >= cambio) guardado = true
    }

    fun alFallar() {
        fallo = true
        guardado = false
    }

    /** `true` una sola vez por tanda, cuando corresponde mostrar el aviso. */
    fun avisoEn(ahoraMs: Long): Boolean {
        val cambio = ultimoCambio ?: return false
        if (fallo || !guardado || ahoraMs - cambio < ESPERA_AVISO_GUARDADO_MS) return false
        ultimoCambio = null
        guardado = false
        return true
    }
}
