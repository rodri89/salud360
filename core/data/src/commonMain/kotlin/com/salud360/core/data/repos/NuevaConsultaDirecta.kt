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
): AlLlegarConNuevaConsulta = when {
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
