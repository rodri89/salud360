package com.salud360.core.data.repos

import com.salud360.core.data.hcgeneral.normalizarCodigoHc
import com.salud360.core.data.hcgeneral.normalizarHistoriasClinicas
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.pacientes.Paciente

/**
 * Spec 009, RF-25 a RF-28 y RF-26b: qué ve de la ficha del paciente cada usuario según las historias clínicas que tiene
 * habilitadas ([habilitadas], las que decide `historiasClinicasVisibles`: la secretaria y el administrador, ninguna). Lo
 * que no se ve no se borra (RF-27). Hepatología cuenta como la HC general. Todo puro (constitución, principio 4).
 */

/** Código de la única HC que trae padre, madre y hermanos (RF-26b, D8). */
private const val PEDIATRIA = "pediatria"

/**
 * Las consultas que se muestran (RF-25, RF-28): solo las de las HC [habilitadas]. Con fichas gemelas (RF-16),
 * [registroPorHc] dice de qué registro se muestran las de cada HC: el dueño de la ficha elegida, o `null` mientras no se
 * eligió (no se muestra ninguna de esa HC). Una HC que no está en [registroPorHc] muestra todas las suyas.
 */
fun consultasVisibles(consultas: List<Consulta>, habilitadas: List<String>, registroPorHc: Map<String, Id?> = emptyMap()): List<Consulta> {
    val hc = normalizarHistoriasClinicas(habilitadas).toSet()
    val registros = registroPorHc.mapKeys { (esp, _) -> normalizarCodigoHc(esp) }
    return consultas.filter { c ->
        val esp = normalizarCodigoHc(c.especialidad) ?: return@filter false
        esp in hc && (esp !in registros || registros[esp] == c.pacienteId)
    }
}

/** Los motivos de error de la lectura de la ficha, solo de las HC [habilitadas] (RF-26): nunca se nombra una HC ajena. */
fun motivosVisibles(lecturas: List<LecturaDeLaFicha>, habilitadas: List<String>): List<String> {
    val hc = normalizarHistoriasClinicas(habilitadas).toSet()
    return motivosDeLaFicha(lecturas.filter { normalizarCodigoHc(it.especialidad) in hc })
}

/** ¿Se muestran (y se editan) padre, madre, sus teléfonos y hermanos? Solo con pediatría habilitada (RF-26b, D8). */
fun muestraDatosDePediatria(habilitadas: List<String>): Boolean = PEDIATRIA in normalizarHistoriasClinicas(habilitadas)

/**
 * Los datos personales que se muestran (RF-26b, D8): padre, madre, sus teléfonos y la cantidad de hermanos solo con
 * pediatría habilitada; los comunes (teléfono, mail, domicilio, obra social, fecha de nacimiento, sexo…), siempre.
 */
fun datosPersonalesVisibles(p: Paciente, habilitadas: List<String>): Paciente =
    if (muestraDatosDePediatria(habilitadas)) p
    else p.copy(nombreMadre = "", telefonoMadre = "", nombrePadre = "", telefonoPadre = "", cantidadHermanos = null)

/**
 * La ficha que se guarda después de editar la que mostró [datosPersonalesVisibles]: lo que no se mostró se toma de
 * [original] (nunca se pisa con el vacío que se mostró, principio 3); lo que se mostró queda como lo dejó el usuario.
 */
fun conservarDatosOcultos(editado: Paciente, original: Paciente, habilitadas: List<String>): Paciente =
    if (muestraDatosDePediatria(habilitadas)) editado
    else editado.copy(
        nombreMadre = original.nombreMadre, telefonoMadre = original.telefonoMadre, nombrePadre = original.nombrePadre,
        telefonoPadre = original.telefonoPadre, cantidadHermanos = original.cantidadHermanos,
    )
