package com.salud360.core.data.pediatria

import com.salud360.core.model.Id
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.FichaAntecedente
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.data.repos.HcPediatriaBackend

/*
 * Spec 011, T14: lo que ve la pantalla de antecedentes de pediatría, armado con las reglas de T10 y T11. Sin red ni base: el
 * repositorio y el ViewModel le pasan la copia local, la versión del servidor, los avisos y la vista elegida.
 */

/** Las dos vistas de los ítems (RF-18). «Uno por vez» por defecto. */
enum class VistaDeItems { UNO_POR_VEZ, TODOS }

/** Dónde se recuerda la vista: una por dispositivo, para todos los pacientes y médicos (RF-20, D1). */
const val CLAVE_VISTA_DE_ITEMS = "hc.antecedentes.vista"

fun vistaDesdeTexto(texto: String?): VistaDeItems = VistaDeItems.entries.firstOrNull { it.name == texto } ?: VistaDeItems.UNO_POR_VEZ

/** Un cambio del médico en un campo del ítem o de la ficha de familiares. */
sealed interface CambioDeCampo {
    data class Estado(val estado: EstadoCasilla) : CambioDeCampo
    data class Detalle(val texto: String) : CambioDeCampo
    data class Texto(val texto: String) : CambioDeCampo
}

/** El cambio con las reglas de los tres estados (RF-2 a RF-4). */
fun aplicarCambio(ficha: FichaAntecedente, clave: String, cambio: CambioDeCampo): FichaAntecedente = when (cambio) {
    is CambioDeCampo.Estado -> aplicarEstado(ficha, clave, cambio.estado)
    is CambioDeCampo.Detalle -> aplicarDetalle(ficha, clave, cambio.texto)
    is CambioDeCampo.Texto -> aplicarTexto(ficha, clave, cambio.texto)
}

/** Si una consulta de pediatría «se envía»: abierta y del médico de la sesión (RF-25, RF-28). */
fun seEnvia(consulta: Consulta, medicoId: Id): Boolean = consulta.estado == EstadoConsulta.ABIERTA && consulta.medicoId == medicoId

/** Todo lo que necesita [armarAntecedentesPediatria]. */
data class EntradaAntecedentes(
    val consulta: Consulta,
    val medicoId: Id,
    /** La copia local del paciente, sin las filas leídas de un servidor viejo. */
    val copia: List<FichaAntecedente>,
    /** Lo de esta consulta leído de un servidor viejo (RF-56). */
    val leidasServidorViejo: List<FichaAntecedente>,
    val avisos: List<AvisoParaCopiar>,
    /** Las filas de `antecedente` de pediatría del paciente (la nota de personales vieja, RF-41). */
    val antecedentes: List<Antecedente>,
    /** Lo pendiente de la versión anterior de esta consulta que espera «Nuevo ítem» (RF-52). */
    val pendientesViejosDeLaConsulta: Int,
    val version: VersionServidor,
    /** Por qué no se pudo leer el bloque de antecedentes de esta consulta (RF-43). */
    val error: String?,
    /** El aviso del último envío: lo que la web no guardó o el servidor viejo (RF-42, RF-46). */
    val avisoDeEnvio: String?,
    val topes: Map<String, Int>,
    val vista: VistaDeItems,
)

/** Lo que muestra la pantalla de antecedentes de pediatría. */
data class AntecedentesPediatriaUi(
    /** Los ítems en orden de número (RF-21). */
    val items: List<FichaAntecedente>,
    /** Los ítems en el orden de la vista elegida: «Todos», del más nuevo al más viejo (RF-18). */
    val itemsEnVista: List<FichaAntecedente>,
    /** El ítem que abre «Uno por vez» (RF-19). */
    val itemInicial: FichaAntecedente?,
    val vista: VistaDeItems,
    val puedeNuevoItem: Boolean,
    val numeroProvisorio: Int,
    /** El único ítem que se puede cargar: el de la app para esta consulta, abierta y que se envía (RF-28). */
    val itemEditableId: Id?,
    val familiares: FichaAntecedente?,
    val familiaresSoloLectura: Boolean,
    val avisoFichaNoVigente: String?,
    val avisoServidorViejo: String?,
    val error: String?,
    val avisoDeEnvio: String?,
    val avisoNuevoItem: String?,
    val avisosParaCopiar: List<AvisoParaCopiar>,
    val notaPersonalesVieja: String?,
    val topes: Map<String, Int>,
    /** Todo solo para leer: el servidor es viejo (RF-56). */
    val soloLectura: Boolean,
)

fun armarAntecedentesPediatria(e: EntradaAntecedentes): AntecedentesPediatriaUi {
    val c = e.consulta
    // Con el servidor viejo, o con el bloque de antecedentes roto (RF-43), todo queda solo para leer con lo último leído.
    val viejo = e.version == VersionServidor.VIEJO || e.error != null
    val envia = seEnvia(c, e.medicoId) && !viejo
    val abierta = c.estado == EstadoConsulta.ABIERTA

    val personalesCopia = e.copia.filter { it.categoria == FichaAntecedente.PERSONALES }
    val leidaItem = e.leidasServidorViejo.firstOrNull { it.categoria == FichaAntecedente.PERSONALES }
    val leidaFamiliares = e.leidasServidorViejo.firstOrNull { it.categoria == FichaAntecedente.FAMILIARES }
    // Con el servidor viejo se ve lo de esta consulta tal como lo leyó (RF-56); si todavía no se leyó, la copia, solo para leer.
    val items = ordenar(if (viejo && leidaItem != null) listOf(leidaItem) else personalesCopia)

    val vigente = e.copia.firstOrNull { it.categoria == FichaAntecedente.FAMILIARES && it.rol == FichaAntecedente.ROL_VIGENTE }
    val propia = e.copia.firstOrNull {
        it.categoria == FichaAntecedente.FAMILIARES && it.rol == FichaAntecedente.ROL_PROPIA && esDeLaConsulta(it, c.id, c.remotoId)
    }
    val vistaFamiliares = fichaFamiliaresAMostrar(vigente, propia)
    val familiares = if (viejo && leidaFamiliares != null) leidaFamiliares else vistaFamiliares.ficha

    val itemDeEsta = itemDeLaConsulta(personalesCopia, c.id, c.remotoId)
    val nota = e.antecedentes.firstOrNull { it.categoria == FichaAntecedente.PERSONALES && it.clave == CamposPediatria.NOTA }?.detalle

    return AntecedentesPediatriaUi(
        items = items,
        itemsEnVista = if (e.vista == VistaDeItems.TODOS) items.reversed() else items,
        itemInicial = itemInicial(items, c.id, c.remotoId),
        vista = e.vista,
        puedeNuevoItem = !viejo && muestraNuevoItem(personalesCopia, c.id, c.remotoId, abierta, envia),
        numeroProvisorio = numeroProvisorio(personalesCopia, c.id, c.remotoId),
        itemEditableId = itemDeEsta?.takeIf { !viejo && puedeEditarItem(it, c.id, c.remotoId, abierta, envia) }?.id,
        familiares = familiares,
        familiaresSoloLectura = viejo || familiaresSoloLectura(vistaFamiliares, abierta, envia),
        avisoFichaNoVigente = AVISO_FICHA_NO_VIGENTE.takeIf { !viejo && vistaFamiliares.propiaNoVigente },
        avisoServidorViejo = AVISO_SERVIDOR_VIEJO.takeIf { e.version == VersionServidor.VIEJO },
        error = e.error,
        avisoDeEnvio = e.avisoDeEnvio,
        avisoNuevoItem = AVISO_TOCA_NUEVO_ITEM.takeIf { envia && e.pendientesViejosDeLaConsulta > 0 && itemDeEsta == null },
        avisosParaCopiar = avisosAMostrar(e.avisos, vigente, e.version).mostrar,
        notaPersonalesVieja = nota?.takeIf { it.isNotBlank() },
        topes = e.topes,
        soloLectura = viejo,
    )
}

/** Las internaciones de cada ítem a la vista y las que no tienen ítem visible («Otras internaciones», RF-35). */
data class InternacionesAgrupadas(val porItem: Map<Id, List<RegistroClinico>>, val otras: List<RegistroClinico>) {
    fun de(itemId: Id): List<RegistroClinico> = porItem[itemId].orEmpty()
}

/**
 * Cada internación activa va en el ítem del que cuelga: por la ficha del dispositivo (`_item`) o por el id de la web del ítem
 * (`_item_remoto`). Las demás (ítem de una consulta dada de baja, o sin ítem conocido) van a «Otras internaciones», solo para
 * leer, para que ninguna desaparezca (RF-35).
 */
fun agruparInternaciones(items: List<FichaAntecedente>, registros: List<RegistroClinico>): InternacionesAgrupadas {
    val porItem = mutableMapOf<Id, MutableList<RegistroClinico>>()
    val otras = mutableListOf<RegistroClinico>()
    for (r in registros) {
        if (r.tipo != CATEGORIA_INTERNACION || !r.activo) continue
        val local = r.campos[HcPediatriaBackend.CAMPO_ITEM]
        val remoto = r.campos[HcPediatriaBackend.CAMPO_ITEM_REMOTO]
        val item = items.firstOrNull { it.id == local } ?: items.firstOrNull { !remoto.isNullOrBlank() && it.remotoId == remoto }
        if (item == null) otras += r else porItem.getOrPut(item.id) { mutableListOf() } += r
    }
    return InternacionesAgrupadas(porItem, otras)
}

/** Los estados que se ofrecen en una casilla: «Internaciones» queda en Sí mientras el ítem tenga internaciones (RF-39). */
fun estadosPermitidos(clave: String, cantidadDeInternaciones: Int): List<EstadoCasilla> =
    if (clave == CamposPediatria.INTERNACIONES && cantidadDeInternaciones > 0) listOf(EstadoCasilla.SI) else EstadoCasilla.entries.toList()
