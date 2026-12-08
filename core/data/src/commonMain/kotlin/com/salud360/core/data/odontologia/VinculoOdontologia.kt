package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.documentoParaHc
import com.salud360.core.data.hcgeneral.idLocalDeFicha
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.model.Id
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate

// Vínculo de un paciente de la app con su ficha de odontología (spec 102, RF-21 a RF-29c). La base de odontología no guarda el
// paciente de turnos: se vincula **solo por DNI**, comparado como número (la regla de documento de la spec 002), y el vínculo
// queda solo en el dispositivo. Puro: lo usa `PacientesHcRepository` con la estrategia `POR_DNI`.

object TextosVinculoOdontologia {
    /** RF-23, con el documento tal como está en la ficha del paciente. */
    fun documentoInvalido(dni: String): String =
        "El documento «$dni» no sirve para la historia clínica de odontología: corregilo en la ficha del paciente"

    /** RF-24. */
    fun sinFicha(dni: String): String = "No hay una ficha de odontología con el DNI $dni en tu cartera de la web"

    /** RF-25. */
    fun variasFichas(dni: String): String =
        "Hay más de una ficha de odontología con el DNI $dni en la web: avisale al administrador de la web"

    /** RF-29c. */
    const val YA_NO_VINCULADO = "Este paciente ya no está vinculado con una ficha de tu cartera de odontología de la web"
}

/** Por qué un paciente no quedó vinculado. */
enum class MotivoSinVinculo { DOCUMENTO_INVALIDO, SIN_FICHA, VARIAS_FICHAS, YA_NO_VINCULADO }

/** Cómo terminó el intento de vincular un paciente con su ficha de odontología. */
sealed interface VinculoPorDni {
    data class Vinculado(val fichaId: Long) : VinculoPorDni

    /** RF-23 a RF-25 y RF-29c: no se vincula; [mensaje] es el que se muestra arriba de la HC (RF-26). */
    data class SinVincular(val motivo: MotivoSinVinculo, val mensaje: String) : VinculoPorDni

    /** La búsqueda falló (sin conexión, sesión, licencia…): [error] es el original, para armar el motivo (RF-60). */
    data class NoSePudo(val error: TobbException) : VinculoPorDni
}

/**
 * RF-22 a RF-25: con las fichas de la cartera que trajo la búsqueda por DNI, una sola (contando solo las de ese DNI, como
 * número) vincula; ninguna o varias, no. Con un DNI que no sirve no se busca (quien llama no pide nada).
 */
fun decidirVinculoPorDni(dniPaciente: String, fichas: List<HcPacienteFicha>): VinculoPorDni {
    val dni = documentoParaHc(dniPaciente)
        ?: return VinculoPorDni.SinVincular(MotivoSinVinculo.DOCUMENTO_INVALIDO, TextosVinculoOdontologia.documentoInvalido(dniPaciente))
    val coinciden = fichas.filter { documentoParaHc(it.dni) == dni }.map { it.id }.distinct()
    return when (coinciden.size) {
        1 -> VinculoPorDni.Vinculado(coinciden.single())
        0 -> VinculoPorDni.SinVincular(MotivoSinVinculo.SIN_FICHA, TextosVinculoOdontologia.sinFicha(dni))
        else -> VinculoPorDni.SinVincular(MotivoSinVinculo.VARIAS_FICHAS, TextosVinculoOdontologia.variasFichas(dni))
    }
}

/** Con qué paciente del dispositivo queda una ficha de la cartera (RF-27). */
sealed interface EmparejamientoCartera {
    val pacienteId: Id

    /** El único paciente de la app con ese DNI: la ficha se toma como ese paciente. */
    data class DeLaApp(override val pacienteId: Id) : EmparejamientoCartera

    /** Ninguno o varios (o la ficha no tiene un DNI válido): un paciente propio de odontología, siempre el mismo. */
    data class Propio(override val pacienteId: Id) : EmparejamientoCartera
}

/**
 * Los pacientes de la app por DNI (como número), para emparejar la cartera de [especialidad]. Los propios de esa HC
 * (`hc-<especialidad>-p…`) no cuentan: son copias de una ficha, no «un paciente de la app» con ese DNI. Los de DNI inválido,
 * tampoco. Los [satelites] (fichas gemelas de la spec 009) tampoco: son la misma persona que su principal.
 */
fun indicePorDni(pacientes: List<Pair<Id, String>>, especialidad: String, satelites: Set<Id> = emptySet()): Map<String, List<Id>> {
    val propios = "hc-$especialidad-p"
    return pacientes
        .filter { (id, _) -> !id.startsWith(propios) && id !in satelites }
        .mapNotNull { (id, dni) -> documentoParaHc(dni)?.let { it to id } }
        .groupBy({ it.first }, { it.second })
}

/** Los DNI (como número, solo los válidos) que tienen más de una ficha distinta en [fichas] (spec 009, 102 RF-25 modificada). */
fun dnisRepetidos(fichas: List<HcPacienteFicha>): Set<String> =
    fichas.mapNotNull { f -> documentoParaHc(f.dni)?.let { it to f.id } }.distinct()
        .groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }.keys

/**
 * RF-27: un solo paciente de la app con el DNI de la ficha → ese; ninguno o varios → el propio. Con la spec 009, una ficha
 * cuyo DNI está en [dnisRepetidos] también va con su id propio: si son fichas gemelas o personas distintas lo decide el
 * unificador (009 RF-15, RF-19), nunca la cartera.
 */
fun emparejarFicha(
    ficha: HcPacienteFicha,
    indice: Map<String, List<Id>>,
    especialidad: String,
    dnisRepetidos: Set<String> = emptySet(),
): EmparejamientoCartera {
    val dni = documentoParaHc(ficha.dni)
    val coinciden = dni?.takeIf { it !in dnisRepetidos }?.let { indice[it] }.orEmpty()
    return coinciden.singleOrNull()?.let { EmparejamientoCartera.DeLaApp(it) }
        ?: EmparejamientoCartera.Propio(idLocalDeFicha(especialidad, ficha))
}

/**
 * RF-29: el paciente con los vacíos completados con la ficha (también el sexo y la fecha de nacimiento). Lo ya cargado no se
 * pisa ni con un vacío ni con otro valor; el DNI nunca cambia.
 */
fun completarConFicha(p: Paciente, f: HcPacienteFicha): Paciente {
    fun String.o(otro: String): String = ifBlank { otro.trim() }
    return p.copy(
        nombre = p.nombre.o(f.nombre),
        apellido = p.apellido.o(f.apellido),
        sexo = p.sexo ?: f.sexo?.trim()?.uppercase()?.let { s -> Sexo.entries.firstOrNull { it.name == s } },
        // La fecha vacía de la web (`1000-01-01`) no es una fecha: no completa nada (spec 104).
        fechaNacimiento = p.fechaNacimiento ?: fechaDeLaFicha(f.fechaNacimiento),
        telefono = p.telefono.o(f.telefono),
        mail = p.mail.o(f.mail),
        domicilio = p.domicilio.o(f.domicilio),
        localidad = p.localidad.o(f.localidad),
        obraSocial = p.obraSocial.o(f.obraSocial),
        numeroAfiliado = p.numeroAfiliado.o(f.numeroAfiliado),
        obraSocialPlan = p.obraSocialPlan.o(f.obraSocialPlan),
    )
}

/**
 * RF-29c, con una cartera **completa y correcta** ([cartera] por id de ficha): el vínculo sigue si la ficha vuelve con el
 * mismo DNI (como número) que el paciente de la app; si no vuelve, o vuelve con otro, se descarta.
 */
fun vinculoSigueValiendo(fichaId: Long, dniPaciente: String, cartera: Map<Long, HcPacienteFicha>): Boolean {
    val ficha = cartera[fichaId] ?: return false
    val dni = documentoParaHc(dniPaciente) ?: return false
    return documentoParaHc(ficha.dni) == dni
}

/** Qué pasa con el vínculo cuando la web responde «no corresponde» al pedir el contenido de un paciente vinculado. */
data class ConsecuenciaNoCorresponde(val motivo: MotivoSinVinculo, val mensaje: String, val descartarVinculo: Boolean)

/** RF-29c: se muestra «ya no está vinculado», pero el vínculo no se descarta hasta que lo confirme la cartera. */
fun alNoCorresponderElContenido(): ConsecuenciaNoCorresponde =
    ConsecuenciaNoCorresponde(MotivoSinVinculo.YA_NO_VINCULADO, TextosVinculoOdontologia.YA_NO_VINCULADO, descartarVinculo = false)
