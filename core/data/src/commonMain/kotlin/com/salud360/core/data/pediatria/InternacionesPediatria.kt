package com.salud360.core.data.pediatria

import com.salud360.core.data.repos.HcPediatriaBackend
import com.salud360.core.model.Id
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico

/*
 * Spec 011 (RF-37, RF-46, RF-52 a RF-54): de qué consulta sale cada internación pendiente de pediatría y cuándo. La pantalla la
 * guarda del paciente (sin consulta) y colgada de su ítem por el id local (`_item`); sale **solo** con la consulta de su ítem y
 * cuando el ítem ya tiene id en la web, para viajar siempre con `item_id` (sin él, la API la colgaría del ítem de la consulta que
 * drena, que es lo que hace para la app instalada). Sin red ni base.
 */

sealed interface DestinoDeInternacion {
    /** Ya tiene id en la web: sus cambios van como actualización de esa internación, con cualquier consulta (RF-54). */
    data object Actualizacion : DestinoDeInternacion

    /** Cuelga de un ítem de [consultaId]; [listo] cuando el ítem ya tiene id en la web y puede viajar con su `item_id`. */
    data class ConSuItem(val consultaId: Id?, val listo: Boolean) : DestinoDeInternacion

    /** Sin ítem conocido: la dejó la versión anterior. Espera «Nuevo ítem» (RF-52) o va al aviso para copiar (RF-53). */
    data object DeLaVersionAnterior : DestinoDeInternacion
}

fun destinoDeInternacion(r: RegistroClinico, fichas: Map<Id, FichaAntecedente>): DestinoDeInternacion {
    if (r.remotoId.isNotBlank()) return DestinoDeInternacion.Actualizacion
    val item = r.campos[HcPediatriaBackend.CAMPO_ITEM]?.let { fichas[it] }?.takeIf { it.categoria == FichaAntecedente.PERSONALES }
        ?: return DestinoDeInternacion.DeLaVersionAnterior
    return DestinoDeInternacion.ConSuItem(item.consultaId, listo = item.remotoId.isNotBlank())
}

/** Las internaciones que salen con [consultaId]: las actualizaciones y las de su ítem que ya tiene id en la web. */
fun internacionesQueSalenCon(consultaId: Id, internaciones: List<RegistroClinico>, fichas: Map<Id, FichaAntecedente>): List<RegistroClinico> =
    internaciones.filter {
        when (val d = destinoDeInternacion(it, fichas)) {
            DestinoDeInternacion.Actualizacion -> true
            is DestinoDeInternacion.ConSuItem -> d.listo && d.consultaId == consultaId
            DestinoDeInternacion.DeLaVersionAnterior -> false
        }
    }

/** Si [consultaId] tiene internaciones de su ítem sin enviar: solo esas hacen esperar a su cierre (RF-46). */
fun hayInternacionesDeLaConsulta(consultaId: Id, internaciones: List<RegistroClinico>, fichas: Map<Id, FichaAntecedente>): Boolean =
    internaciones.any { (destinoDeInternacion(it, fichas) as? DestinoDeInternacion.ConSuItem)?.consultaId == consultaId }

/** La consulta con la que hay que programar el envío de una internación: la de su ítem; si no lo tiene, la anotada (o ninguna). */
fun consultaDeLaInternacion(r: RegistroClinico, fichas: Map<Id, FichaAntecedente>): Id? =
    (destinoDeInternacion(r, fichas) as? DestinoDeInternacion.ConSuItem)?.consultaId ?: r.consultaId

/** Si una internación de la versión anterior espera el «Nuevo ítem» de [consultaId] (RF-52): sin consulta anotada, la de cualquiera. */
fun esperaNuevoItemEn(r: RegistroClinico, consultaId: Id): Boolean = r.consultaId == null || r.consultaId == consultaId

sealed interface PasoInternacionVieja {
    val registroId: Id

    /** Se cuelga del ítem de la app de una consulta que se envía y sale con él. */
    data class Adjuntar(override val registroId: Id, val itemId: Id) : PasoInternacionVieja

    /** Queda pendiente con el aviso «Tocá “Nuevo ítem”» en esa consulta (RF-52). */
    data class Esperar(override val registroId: Id, val consultaId: Id) : PasoInternacionVieja

    /** Ninguna consulta suya se envía: va al aviso para copiar a mano y deja de estar pendiente (RF-53). */
    data class AvisoYLimpiar(override val registroId: Id, val texto: String) : PasoInternacionVieja
}

/**
 * Las internaciones pendientes de la versión anterior, sin ítem (D15; solo con el servidor actualizado, lo decide quien llama).
 * Esa versión las guardaba del paciente: sin consulta anotada sirve cualquiera de [consultasQueSeEnvian] (la más nueva primero);
 * con consulta anotada, solo esa. Nunca se crea un ítem sola: si la consulta no lo tiene, espera (RF-52).
 *
 * @param itemDeLaApp el ítem creado con «Nuevo ítem» de esa consulta, si lo tiene
 */
fun transicionInternacionesViejas(
    viejas: List<RegistroClinico>,
    consultasQueSeEnvian: List<Consulta>,
    itemDeLaApp: (Consulta) -> FichaAntecedente?,
): List<PasoInternacionVieja> {
    val ordenadas = consultasQueSeEnvian.sortedByDescending { it.fecha }
    return viejas.map { r ->
        val candidatas = ordenadas.filter { esperaNuevoItemEn(r, it.id) }
        if (candidatas.isEmpty()) return@map PasoInternacionVieja.AvisoYLimpiar(r.id, textoDeInternacion(r))
        candidatas.firstNotNullOfOrNull { c -> itemDeLaApp(c)?.let { PasoInternacionVieja.Adjuntar(r.id, it.id) } }
            ?: PasoInternacionVieja.Esperar(r.id, candidatas.first().id)
    }
}

private val ETIQUETAS_INTERNACION = linkedMapOf(
    "motivo" to "Motivo", "lugar" to "Lugar", "duracion" to "Duración", "indicacion_alta" to "Indicación al alta",
)

/** «Internación: Motivo: …; Lugar: …» con lo que tenga cargado, para el aviso para copiar. */
fun textoDeInternacion(r: RegistroClinico): String =
    "Internación: " + ETIQUETAS_INTERNACION.mapNotNull { (clave, etiqueta) -> r.campos[clave]?.takeIf { it.isNotBlank() }?.let { "$etiqueta: $it" } }
        .joinToString("; ")

/** Campo interno (no viaja: empieza con `_`) de la internación vieja que pasó al aviso para copiar y nunca llegó a la web. */
const val CAMPO_NO_ENVIADA = "_no_enviada"

/** La internación vieja que va al aviso para copiar (RF-53): queda marcada para verse en «Otras internaciones» como no enviada. */
fun marcarNoEnviada(r: RegistroClinico): RegistroClinico = r.copy(campos = r.campos + (CAMPO_NO_ENVIADA to "1"))

fun noSeEnvioALaWeb(r: RegistroClinico): Boolean = r.campos[CAMPO_NO_ENVIADA] == "1"
