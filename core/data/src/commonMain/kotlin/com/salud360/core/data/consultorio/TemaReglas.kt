package com.salud360.core.data.consultorio

import com.salud360.core.model.Id
import com.salud360.core.model.auth.Rol

// Spec 010: el tema de la app para el médico y la secretaria. Reglas puras: cuál es el consultorio del tema según el rol
// (RF-27, RF-28, RF-33, D7, D16) y qué sale de él. Se separa lo que va en la cabecera de la barra lateral (ícono, título,
// subtítulo y sus colores, RF-24) de los colores por rol de Material, que toman las dos barras (RF-22). El modo oscuro lo
// resuelve el tema de `core/ui` (RF-23); el tipo de letra no forma parte del tema (RF-35).

/**
 * El consultorio del tema, o null si no tiene:
 * - médico: su principal (turnos informa `0` si no tiene), activo o no (RF-33);
 * - secretaria: con exactamente un consultorio activo, ese; con varios, ninguno; con ninguno, [ultimoAplicado];
 * - administrador: nunca.
 * No depende de la pantalla ni del consultorio que se esté mirando (RF-29).
 */
fun consultorioDelTema(rol: Rol, principal: Id?, activosDeLaSecretaria: List<Id>, ultimoAplicado: Id?): Id? = when (rol) {
    Rol.ADMIN -> null
    Rol.MEDICO -> principal?.takeIf { esIdDeConsultorio(it) }
    Rol.SECRETARIA -> {
        val activos = activosDeLaSecretaria.filter { esIdDeConsultorio(it) }.distinct()
        when (activos.size) {
            0 -> ultimoAplicado
            1 -> activos.single()
            else -> null
        }
    }
}

private fun esIdDeConsultorio(id: Id): Boolean = id.isNotBlank() && id != "0"

/** Lo guardado del consultorio del tema. [icono] es la clave del ícono dibujable en `ArchivoStore`, o null (va el logo). */
data class ConsultorioParaElTema(
    val id: Id,
    /** null o en blanco: el dispositivo todavía no conoce el nombre (RF-24). */
    val nombre: String?,
    val estilo: EstiloInformado,
    val icono: String? = null,
)

/** Los roles de color de Material. null = el color de la app para ese rol (RF-25, RF-26); los `sobre*` van en blanco o negro (RF-22). */
data class ColoresDelTema(
    val primario: String? = null,
    val sobrePrimario: String? = null,
    val secundario: String? = null,
    val sobreSecundario: String? = null,
    val terciario: String? = null,
    val sobreTerciario: String? = null,
) {
    companion object {
        val DE_LA_APP = ColoresDelTema()
    }
}

/**
 * La cabecera de la barra lateral (RF-24); la barra inferior no la usa. [titulo] null = el de la app. [colorTitulo] (también
 * el de las opciones y botones de la barra) y [colorSubtitulo] null = los de la app; si el del consultorio no se lee sobre el
 * primario, ya vienen en blanco o negro (`colorLegibleSobre`, cambio del 2026-12-30).
 */
data class CabeceraDeLaBarraLateral(
    val icono: String?,
    val titulo: String?,
    val subtitulo: String,
    val colorTitulo: String?,
    val colorSubtitulo: String?,
)

data class TemaDeLaApp(val colores: ColoresDelTema, val cabecera: CabeceraDeLaBarraLateral)

/**
 * El tema para la sesión, o null si se dibuja como hoy: sin consultorio del tema (RF-27) o administrador (RF-28). Sin
 * estilo propio o sin el dato, colores de la app con la misma cabecera (RF-25); a medias, cada rol faltante con el color
 * de la app (RF-26). [nombreUsuario] es «Nombre Apellido».
 */
fun temaDeLaApp(consultorio: ConsultorioParaElTema?, nombreUsuario: String, rol: Rol): TemaDeLaApp? {
    if (consultorio == null) return null
    val rolVisible = when (rol) {
        Rol.ADMIN -> return null
        Rol.MEDICO -> "Médico"
        Rol.SECRETARIA -> "Secretaria"
    }
    val estilo = (consultorio.estilo as? EstiloInformado.ConEstilo)?.valores
    val colores = coloresDelTema(consultorio.estilo)
    val nombre = nombreUsuario.trim()
    return TemaDeLaApp(
        colores = colores,
        cabecera = CabeceraDeLaBarraLateral(
            icono = consultorio.icono,
            titulo = consultorio.nombre?.trim()?.takeIf { it.isNotEmpty() },
            subtitulo = if (nombre.isEmpty()) rolVisible else "$nombre · $rolVisible",
            // Cambio del 2026-12-30: si no se leen sobre el primario, blanco o negro (`colorLegibleSobre`).
            colorTitulo = colorLegibleSobre(estilo?.titulo, estilo?.primario),
            colorSubtitulo = colorLegibleSobre(estilo?.subtitulo, estilo?.primario),
        ),
    )
}

/**
 * Los roles de color de un estilo informado (también para el login tematizado, T12): sin estilo propio o sin el dato, los de
 * la app (RF-25); a medias, cada rol faltante con el de la app (RF-26); los `sobre*` en blanco o negro (RF-22).
 */
fun coloresDelTema(estilo: EstiloInformado): ColoresDelTema {
    val v = (estilo as? EstiloInformado.ConEstilo)?.valores ?: return ColoresDelTema.DE_LA_APP
    return ColoresDelTema(
        primario = v.primario,
        sobrePrimario = v.primario?.let(::textoSobre),
        secundario = v.secundario,
        sobreSecundario = v.secundario?.let(::textoSobre),
        terciario = v.terciario,
        sobreTerciario = v.terciario?.let(::textoSobre),
    )
}
