package com.salud360.core.data.odontologia

import com.salud360.core.data.admin.normalizarNombre
import com.salud360.core.data.network.hc.DeudoresDto
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.Id
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours

// Deudores de odontología (spec 103): reglas puras sobre el listado que manda la web (`GET deudores`) y sobre las filas del
// trabajo realizado del dispositivo («De tus trabajos»). Lo usan `DeudoresRepository`, la pantalla y la sección.

/** Un deudor: la ficha de la web, sus datos y el saldo del médico con el paciente en **centavos** (RF-12). */
data class Deudor(
    val fichaId: Long,
    val apellido: String,
    val nombre: String,
    val dni: String,
    val telefono: String,
    val saldo: Long,
    val fechaUltimoTrabajo: LocalDate?,
)

/** El listado traído completo y correcto (RF-41, RF-42): total exacto en centavos y cuándo se trajo ([actualizado], ms). */
data class ListadoDeDeudores(
    val deudores: List<Deudor>,
    val cantidad: Int,
    val total: Long,
    val incompleta: Boolean,
    val actualizado: Long,
)

object TextosDeudores {
    const val TITULO = "Deudores"
    const val SIN_DEUDORES = "No hay pacientes con saldo pendiente."
    const val SIN_COINCIDENCIAS = "No hay deudores que coincidan con la búsqueda"
    const val TOPE = "Se muestran los 1000 de mayor deuda"
    const val CAMBIOS_SIN_ENVIAR = "Hay cambios sin enviar"
    const val DE_TUS_TRABAJOS_REALIZADOS = "De tus trabajos realizados"
    const val DE_TUS_TRABAJOS = "De tus trabajos"
}

/**
 * RF-42: el listado de la respuesta, o `null` si algo no se entiende (un saldo, el total o una fecha): una respuesta dudosa no
 * reemplaza lo guardado.
 */
fun listadoDeLaWeb(dto: DeudoresDto, actualizado: Long): ListadoDeDeudores? {
    val total = centavosDeLaWeb(dto.total) ?: return null
    val deudores = dto.deudores.map { d ->
        val saldo = centavosDeLaWeb(d.saldo) ?: return null
        val fecha = d.fechaUltimoTrabajo?.takeIf { it.isNotBlank() }?.let { diaDeLaWeb(it) ?: return null }
        Deudor(d.pacienteId, d.apellido.trim(), d.nombre.trim(), d.dni.trim(), d.telefono.trim(), saldo, fecha)
    }
    return ListadoDeDeudores(ordenarDeudores(deudores), dto.cantidad, total, dto.incompleta, actualizado)
}

/** RF-14: de mayor a menor deuda; a igual saldo, por apellido y nombre. */
fun ordenarDeudores(lista: List<Deudor>): List<Deudor> =
    lista.sortedWith(compareByDescending<Deudor> { it.saldo }.thenBy { it.apellido }.thenBy { it.nombre })

/**
 * Spec 009 (RF-22): una fila por paciente. Los deudores cuyas fichas son de un principal y sus satélites (fichas gemelas) van en
 * una fila con el saldo sumado y el último trabajo de cualquiera; la fila es la de la ficha del principal o, si no está, la de
 * mayor deuda. [registroDeFicha]: ficha → registro del dispositivo vinculado; [principalDe]: satélite → principal. La cantidad
 * pasa a contar filas; el total no cambia. Agrupar lo ya agrupado no cambia nada.
 */
fun agruparDeudores(listado: ListadoDeDeudores, registroDeFicha: Map<Long, Id>, principalDe: Map<Id, Id>): ListadoDeDeudores {
    fun grupo(d: Deudor): Any = registroDeFicha[d.fichaId]?.let { principalDe[it] ?: it } ?: d.fichaId
    val grupos = ordenarDeudores(listado.deudores).groupBy(::grupo)
    if (grupos.size == listado.deudores.size) return listado
    val filas = grupos.map { (clave, deudores) ->
        val fila = deudores.firstOrNull { registroDeFicha[it.fichaId] == clave } ?: deudores.first()
        fila.copy(saldo = deudores.sumOf { it.saldo }, fechaUltimoTrabajo = deudores.mapNotNull { it.fechaUltimoTrabajo }.maxOrNull())
    }
    return listado.copy(deudores = ordenarDeudores(filas), cantidad = listado.cantidad - (listado.deudores.size - filas.size))
}

/** RF-13, RF-15: dos decimales, coma, sin separador de miles (como la 102, RF-44b). */
fun textoDeMontoDeDeudores(centavos: Long): String = montoParaMostrar(centavos)

private val NO_DIGITOS_DNI = Regex("[.\\s]")

/**
 * RF-20: filtra por nombre, apellido o DNI, sin mayúsculas ni tildes; el DNI también con puntos o espacios. Cada palabra de
 * [texto] tiene que estar en «apellido nombre dni». Vacío: todos.
 */
fun filtrarDeudores(lista: List<Deudor>, texto: String): List<Deudor> {
    val buscado = normalizarNombre(texto)
    if (buscado.isEmpty()) return lista
    val comoDni = texto.replace(NO_DIGITOS_DNI, "")
    if (comoDni.isNotEmpty() && comoDni.all { it.isDigit() }) return lista.filter { it.dni.replace(NO_DIGITOS_DNI, "").contains(comoDni) }
    val palabras = buscado.split(' ')
    return lista.filter { d ->
        val donde = normalizarNombre("${d.apellido} ${d.nombre} ${d.dni}")
        palabras.all { donde.contains(it) }
    }
}

/** RF-21. */
fun textoNdeM(n: Int, m: Int): String = "$n de $m deudores"

private val DIFERENCIA_ARGENTINA = 3.hours

/** RF-41: «Actualizado el dd/mm/aaaa hh:mm», en hora de Argentina. */
fun textoActualizado(ms: Long): String {
    val f = (kotlin.time.Instant.fromEpochMilliseconds(ms) - DIFERENCIA_ARGENTINA).toLocalDateTime(TimeZone.UTC)
    fun Int.dos() = toString().padStart(2, '0')
    return "Actualizado el ${f.day.dos()}/${f.month.number.dos()}/${f.year} ${f.hour.dos()}:${f.minute.dos()}"
}

/**
 * RF-36: si la fila del trabajo realizado [id] es del médico [medicoId]: la marca de la web guardada **para ese médico**
 * (`true`/`false`); una fila creada en el dispositivo sin confirmar (`odp-`) es suya si su consulta de referencia está en
 * [consultasDelMedico]. `null`: no se sabe (web vieja, o la marca es de otro médico y todavía no se releyó).
 */
fun filaEsDelMedico(id: Id, consultaId: Id?, campos: Map<String, String>, medicoId: Id, consultasDelMedico: Set<Id>): Boolean? {
    if (esPropioOdontologia(id)) return consultaId != null && consultaId in consultasDelMedico
    if (campos[OdontologiaBackend.CAMPO_DEL_MEDICO_DE] != medicoId) return null
    return when (campos[OdontologiaBackend.CAMPO_DEL_MEDICO]) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

/** RF-36: «De tus trabajos» de la sección (centavos) y si alguna fila del médico tiene un envío sin confirmar. */
data class DeTusTrabajos(val saldo: Long, val conCambiosSinEnviar: Boolean)

/** Una fila de la tabla con si es del médico (`null` = no se sabe). */
data class FilaDelMedico(val trabajo: TrabajoRealizado, val delMedico: Boolean?)

/**
 * RF-36: «De tus trabajos»: el saldo (regla de la tabla, [conSaldos]) solo con las filas del médico. `null` (no se muestra) si
 * no hay ninguna o si de alguna no se sabe.
 */
fun deTusTrabajos(filas: List<FilaDelMedico>): Long? {
    if (filas.any { it.delMedico == null }) return null
    val delMedico = filas.filter { it.delMedico == true }.map { it.trabajo }
    if (delMedico.isEmpty()) return null
    return saldoActual(conSaldos(delMedico))
}

private val ACCIONES_DEL_TRABAJO = setOf(AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.TRABAJO_BAJA)

/** RF-34, RF-36: algún envío vigente (no descartado) del trabajo realizado de las filas [filasDelMedico]. */
fun hayCambiosSinEnviar(envios: List<EnvioOdontologia>, filasDelMedico: Set<Id>): Boolean =
    envios.any { it.accion in ACCIONES_DEL_TRABAJO && it.estado != EstadoEnvioOdontologia.Descartado && it.datoId in filasDelMedico }

/** RF-33: de los envíos del trabajo realizado que había [antes], alguno ya no está (la web lo confirmó). */
fun seConfirmoAlgunTrabajo(antes: List<EnvioOdontologia>, ahora: List<EnvioOdontologia>): Boolean {
    val siguen = ahora.map { it.clave }.toSet()
    return antes.any { it.accion in ACCIONES_DEL_TRABAJO && it.estado != EstadoEnvioOdontologia.Descartado && it.clave !in siguen }
}

const val ESPERA_DEUDORES_MS = 60_000L

/** RF-43: no antes de un minuto del último pedido, salvo «Actualizar». */
fun puedePedirDeudores(ultimoPedido: Long?, ahora: Long, forzado: Boolean): Boolean =
    forzado || ultimoPedido == null || ahora - ultimoPedido >= ESPERA_DEUDORES_MS

/**
 * RF-30, RF-31: la consulta que se abre al tocar un deudor: la primera de la lista de la HC del paciente para ese médico (la
 * más reciente; también las creadas desde la app que esperan su alta); `null` → la HC del paciente.
 */
fun ultimaConsultaDelDeudor(consultas: List<Consulta>, medicoId: Id, extras: List<PacienteExtra>): Consulta? =
    listaDeConsultasDeOdontologia(consultas, medicoId, extras).firstOrNull()?.consulta

/**
 * RF-1: la entrada «Deudores» del menú: solo el médico, con la HC de odontología entre las que ve ([especialidades], las de
 * `historiasClinicasVisibles`) y con la web de odontología en el entorno ([conWebDeOdontologia]). Secretaria y admin, nunca.
 */
fun puedeVerDeudores(rol: Rol, especialidades: List<String>, conWebDeOdontologia: Boolean): Boolean =
    rol == Rol.MEDICO && conWebDeOdontologia && OdontologiaRepository.ESPECIALIDAD in especialidades
