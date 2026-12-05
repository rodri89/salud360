package com.salud360.core.data.repos

// Qué muestra la pantalla de una consulta mientras arma su contenido (bug del 2026-12-05: «me muestra las secciones y luego el
// loading»). Puro: la pantalla solo lo usa.

enum class VistaDeLaConsulta {
    /** Todavía no se vieron las secciones: la carga de pantalla completa. */
    CARGANDO,

    /** Las secciones, con todo listo. */
    SECCIONES,

    /** Las secciones ya se vieron y el contenido se está rearmando: se siguen viendo las últimas, con una barra fina arriba. */
    SECCIONES_ACTUALIZANDO,
}

/** [lista]: la consulta, su definición, su tipo y el paciente están; [yaSeMostro]: las secciones ya se vieron en esta pantalla. */
fun vistaDeLaConsulta(lista: Boolean, yaSeMostro: Boolean): VistaDeLaConsulta = when {
    lista -> VistaDeLaConsulta.SECCIONES
    yaSeMostro -> VistaDeLaConsulta.SECCIONES_ACTUALIZANDO
    else -> VistaDeLaConsulta.CARGANDO
}
