package com.salud360.core.data.repos

/** Qué hace la historia clínica al llegar desde el botón «Nueva consulta» de la ficha del paciente. */
enum class AlLlegarConNuevaConsulta {
    /** Las consultas todavía no se leyeron de la base: no se puede decidir (vacío no es lo mismo que «no cargado»). */
    ESPERAR,

    /** No hacer nada: ya hay una consulta en curso (se muestra con Continuar/Anular) o la especialidad no tiene tipos. */
    NADA,

    /** La especialidad tiene un solo tipo de consulta: se crea directamente. */
    CREAR_DEL_UNICO_TIPO,

    /** Hay varios tipos: se muestra la elección del tipo de consulta. */
    ELEGIR_TIPO,

    /** Spec 102 (RF-54): la HC aporta una vista sin consulta (odontología con la lectura de la web): se abre y no se crea nada. */
    ABRIR_VISTA,

    /** Spec 104: crea la consulta propia de la HC que escribe en la web (odontología con alguna sección habilitada). */
    CREAR_PROPIA,
}

/**
 * Decide qué hacer al llegar a la historia clínica con la señal «nueva consulta». Nunca se crea una segunda consulta si
 * ya hay una abierta: el médico decide si continúa o la anula. [hayAbierta] y [tiposDeConsulta] solo valen cuando
 * [consultasCargadas] es `true`.
 */
fun alLlegarConNuevaConsulta(
    consultasCargadas: Boolean,
    hayAbierta: Boolean,
    tiposDeConsulta: Int,
    /** Spec 102: «Nueva consulta» abre la vista sin consulta ([nuevaConsultaAbreVista]); no hace falta esperar a la base. */
    conVistaSinConsulta: Boolean = false,
    /** Spec 104 (RF-10): escribe alguna sección: se crea siempre una consulta nueva propia, sin «continuar» (no hay en curso). */
    creaPropia: Boolean = false,
): AlLlegarConNuevaConsulta = when {
    creaPropia -> AlLlegarConNuevaConsulta.CREAR_PROPIA
    conVistaSinConsulta -> AlLlegarConNuevaConsulta.ABRIR_VISTA
    !consultasCargadas -> AlLlegarConNuevaConsulta.ESPERAR
    hayAbierta || tiposDeConsulta <= 0 -> AlLlegarConNuevaConsulta.NADA
    tiposDeConsulta == 1 -> AlLlegarConNuevaConsulta.CREAR_DEL_UNICO_TIPO
    else -> AlLlegarConNuevaConsulta.ELEGIR_TIPO
}

/**
 * Spec 102 (RF-54): «Nueva consulta» abre la vista de solo lectura en lugar de crear una consulta solo si la HC la aporta
 * ([tieneVista]), se lee de la web ([leeDeLaWeb], hay URL) y pasó entera a solo lectura con la web ([soloLecturaConLaWeb], su
 * definición declara `avisoSoloLecturaConLaWeb`). Sin URL de odontología, la 101 crea la consulta como siempre.
 */
fun nuevaConsultaAbreVista(tieneVista: Boolean, leeDeLaWeb: Boolean, soloLecturaConLaWeb: Boolean): Boolean =
    tieneVista && leeDeLaWeb && soloLecturaConLaWeb

/**
 * Spec 104 (RF-10b): un solo pedido a la vez; lo que llega mientras tanto (un doble toque en «Nueva consulta») no hace nada.
 * Pensado para la pantalla (un hilo): [correr] devuelve null si ya hay uno en curso.
 */
class UnaALaVez {
    var ocupada: Boolean = false
        private set

    suspend fun <T> correr(bloque: suspend () -> T): T? {
        if (ocupada) return null
        ocupada = true
        try {
            return bloque()
        } finally {
            ocupada = false
        }
    }
}
