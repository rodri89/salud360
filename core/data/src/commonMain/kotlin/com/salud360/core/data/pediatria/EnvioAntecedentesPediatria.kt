package com.salud360.core.data.pediatria

import com.salud360.core.model.Id
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.model.hc.FichaAntecedente

/*
 * Spec 011 (plan §2.2 y §2.3): reglas puras del envío y de la lectura de los antecedentes de pediatría. Sin red ni base: el
 * backend y el repositorio (T12 a T14) las aplican. En el dispositivo, «pendiente de envío» es una ficha con `tocados`
 * (se marcan y se limpian junto con `dirty`).
 */

// ---------------------------------------------------------------- cuerpo del formato nuevo (RF-4, RF-5, RF-7, RF-33)

/** Una parte del cuerpo de `PUT consultas/{id}/antecedentes`: `ref` solo en personales; la `nota` solo en familiares. */
data class ParteAEnviar(val ref: String?, val campos: Map<String, CampoFicha>, val nota: CampoFicha? = null)

/** El cuerpo de `PUT consultas/{id}/antecedentes` (contrato de `md/API_SALUD360_PEDIATRIA.md`). */
data class CuerpoAntecedentes(val personales: ParteAEnviar?, val familiares: ParteAEnviar?)

/**
 * Lo que se manda del ítem de la consulta y de su ficha de familiares: **solo lo tocado**, con la forma del contrato (casilla
 * `{estado, detalle}`, internaciones `{estado}`, textos `{texto}`; un `""` es un vaciado a propósito). El ítem creado con
 * «Nuevo ítem» que sigue vacío y nunca se envió no se manda (RF-33). Null si no hay nada que mandar.
 */
fun cuerpoAEnviar(item: FichaAntecedente?, familiares: FichaAntecedente?): CuerpoAntecedentes? {
    val personales = item?.takeUnless { it.remotoId.isEmpty() && estaVacio(it) }?.let { f ->
        partes(f, CamposPediatria.CASILLAS_PERSONALES + CamposPediatria.INTERNACIONES, listOf(CamposPediatria.ENFERMEDAD_ACTUAL))
            .takeIf { it.isNotEmpty() }?.let { ParteAEnviar(ref = f.id, campos = it) }
    }
    val deFamiliares = familiares?.let { f ->
        val campos = partes(f, CamposPediatria.CASILLAS_FAMILIARES, emptyList())
        val nota = f.campos[CamposPediatria.NOTA]?.takeIf { CamposPediatria.NOTA in f.tocados }?.let { CampoFicha(texto = it.texto.orEmpty()) }
        if (campos.isEmpty() && nota == null) null else ParteAEnviar(ref = null, campos = campos, nota = nota)
    }
    return if (personales == null && deFamiliares == null) null else CuerpoAntecedentes(personales, deFamiliares)
}

/** Los campos tocados de la ficha que son del contrato, con su forma exacta. */
private fun partes(f: FichaAntecedente, casillas: List<String>, textos: List<String>): Map<String, CampoFicha> = buildMap {
    for (clave in f.tocados.sorted()) {
        val campo = f.campos[clave] ?: continue
        when (clave) {
            in textos -> put(clave, CampoFicha(texto = campo.texto.orEmpty()))
            CamposPediatria.INTERNACIONES -> put(clave, CampoFicha(estado = EstadoCasilla.desde(campo.estado).codigo))
            in casillas -> {
                val estado = EstadoCasilla.desde(campo.estado)
                put(clave, CampoFicha(estado = estado.codigo, detalle = if (estado == EstadoCasilla.SI) campo.detalle.orEmpty() else ""))
            }
        }
    }
}

// ---------------------------------------------------------------- confirmación del envío (RF-42)

/** La clave del campo en un `no_guardados` de la API: `personales.alergias.detalle` → `alergias`, `familiares.nota` → `nota`. */
fun claveDeNoGuardado(clave: String): String = clave.split(".").getOrElse(1) { clave }

/**
 * Lo que sigue tocado (pendiente) después de la confirmación de la web: lo que no se mandó, lo que la web no guardó
 * (`no_guardados`, RF-42) y lo que el médico cambió mientras viajaba el pedido. Lo demás se da por enviado.
 *
 * @param actual la ficha tal como está ahora en el dispositivo
 * @param enviado la parte que se mandó
 */
fun tocadosDespuesDeConfirmar(actual: FichaAntecedente, categoria: String, enviado: ParteAEnviar, noGuardados: List<String>): Set<String> {
    val noGuardadas = noGuardados.filter { it.startsWith("$categoria.") }.map(::claveDeNoGuardado).toSet()
    val mandado = enviado.campos + listOfNotNull(enviado.nota?.let { CamposPediatria.NOTA to it })
    val comoSeMandariaHoy = cuerpoAEnviar(
        if (categoria == FichaAntecedente.PERSONALES) actual.copy(remotoId = "x", tocados = mandado.keys) else null,
        if (categoria == FichaAntecedente.FAMILIARES) actual.copy(tocados = mandado.keys) else null,
    )?.let { if (categoria == FichaAntecedente.PERSONALES) it.personales else it.familiares }
    val hoy = comoSeMandariaHoy?.let { it.campos + listOfNotNull(it.nota?.let { n -> CamposPediatria.NOTA to n }) }.orEmpty()
    return actual.tocados.filter { clave -> clave !in mandado || clave in noGuardadas || hoy[clave] != mandado[clave] }.toSet()
}

// ---------------------------------------------------------------- reemplazo al leer (RF-32, RF-34, RF-48 a RF-50, RF-59)

private val FichaAntecedente.pendiente get() = tocados.isNotEmpty()

/**
 * Qué hacer con la copia local de un paciente después de leer de la web con el servidor actualizado:
 * - [guardar]: lo leído, listo para escribir sin pendientes (RF-49), con el id local de la fila que ya estaba si la había
 *   (las internaciones señalan su ítem por ese id);
 * - [borrar]: lo local que la web ya no tiene y no está pendiente (limpia la copia mezclada de versiones anteriores, RF-50);
 * - [pendientesActualizados]: lo pendiente, que no se pisa (RF-48), pero toma el id de la web y el número definitivo
 *   (RF-30, RF-32).
 */
data class ResultadoReemplazo(
    val guardar: List<FichaAntecedente>,
    val borrar: List<Id>,
    val pendientesActualizados: List<FichaAntecedente>,
)

/**
 * El reemplazo se hace por ficha de pediatría (RF-59): solo se tocan las filas locales de [pacienteId]. Se conservan lo
 * pendiente y el ítem vacío de «Nuevo ítem» (RF-34), salvo que la web ya tenga un ítem para esa consulta (RF-32). La nota de
 * personales vieja (RF-41) y los avisos para copiar viven en otras tablas: no los toca.
 */
fun reemplazoAlLeer(pacienteId: Id, locales: List<FichaAntecedente>, leidas: List<FichaAntecedente>): ResultadoReemplazo {
    val propias = locales.filter { it.pacienteId == pacienteId }
    val usadas = mutableSetOf<Id>()
    val guardar = mutableListOf<FichaAntecedente>()
    val borrar = mutableListOf<Id>()
    val pendientesActualizados = mutableListOf<FichaAntecedente>()

    for (leida in leidas) {
        val local = propias.firstOrNull { it.id !in usadas && mismaFicha(it, leida) }
        if (local != null) usadas += local.id
        when {
            local == null -> guardar += leida.copy(tocados = emptySet())
            local.pendiente -> {
                val actualizado = if (local.categoria == FichaAntecedente.PERSONALES) {
                    local.copy(remotoId = leida.remotoId, numero = leida.numero, provisorio = false)
                } else {
                    local.copy(remotoId = leida.remotoId)
                }
                if (actualizado != local) pendientesActualizados += actualizado
            }
            esItemVacioQueSeConserva(local) -> {
                // La web ya tiene un ítem para esa consulta (RF-32): el vacío se va y entra el de la web.
                borrar += local.id
                guardar += leida.copy(tocados = emptySet())
            }
            // El ítem creado en la app sigue siendo de la app (editable en su consulta, RF-28); en familiares manda la web (RF-12).
            else -> guardar += leida.copy(
                id = local.id,
                origen = if (local.categoria == FichaAntecedente.PERSONALES) local.origen else leida.origen,
                tocados = emptySet(),
            )
        }
    }
    borrar += propias.filter { it.id !in usadas && !it.pendiente && !esItemVacioQueSeConserva(it) }.map { it.id }
    return ResultadoReemplazo(guardar, borrar, pendientesActualizados)
}

private fun esItemVacioQueSeConserva(f: FichaAntecedente) =
    f.categoria == FichaAntecedente.PERSONALES && f.origen == FichaAntecedente.ORIGEN_APP && f.remotoId.isEmpty() && estaVacio(f)

/**
 * Si una fila local y una leída son la misma ficha. Personales: el mismo id de la web o, para un ítem de la app sin enviar,
 * la misma consulta. Familiares: la vigente con la vigente (cambia de ficha cuando la web crea otra); la propia con la propia
 * de la misma consulta.
 */
private fun mismaFicha(local: FichaAntecedente, leida: FichaAntecedente): Boolean {
    if (local.categoria != leida.categoria) return false
    return when (local.categoria) {
        FichaAntecedente.PERSONALES -> when {
            local.remotoId.isNotEmpty() -> local.remotoId == leida.remotoId
            else -> mismaConsulta(local, leida)
        }
        else -> when {
            local.rol != leida.rol -> false
            local.rol == FichaAntecedente.ROL_VIGENTE -> true
            local.remotoId.isNotEmpty() && local.remotoId == leida.remotoId -> true
            else -> mismaConsulta(local, leida)
        }
    }
}

private fun mismaConsulta(a: FichaAntecedente, b: FichaAntecedente) =
    (a.consultaId != null && a.consultaId == b.consultaId) || (a.consultaRemota.isNotEmpty() && a.consultaRemota == b.consultaRemota)

// ---------------------------------------------------------------- transición de la versión anterior (RF-51 a RF-53, D15)

const val AVISO_TOCA_NUEVO_ITEM = "Tocá “Nuevo ítem” para enviar estos antecedentes"

/** Qué se hace con un antecedente pendiente que dejó la versión anterior de la app (fila de `antecedente`). */
enum class AccionTransicion {
    /** Se aplica en el ítem de su consulta y viaja con él (RF-51). */
    APLICAR_EN_ITEM,

    /** Se aplica en la ficha de familiares de su consulta y viaja con ella (RF-51: en familiares, siempre). */
    APLICAR_EN_FAMILIARES,

    /** Queda pendiente con [AVISO_TOCA_NUEVO_ITEM] hasta que el médico crea el ítem (RF-52). */
    ESPERAR_NUEVO_ITEM,

    /** Su consulta ya no se envía: va al aviso para copiar a mano y deja de estar pendiente (RF-53). */
    AVISO_Y_LIMPIAR,

    /** Deja de estar pendiente sin mandarse: las notas (D5, RF-41) y la enfermedad actual vacía (no borra nada en la web). */
    LIMPIAR,
}

/**
 * Un paso de la transición. [campo]: el valor que se aplica (también el que espera al «Nuevo ítem»). [aviso]: texto para el
 * aviso de copiar a mano: el detalle de una casilla que la versión anterior dejó en «no» (que pasa a «sin cargar», RF-51) o lo
 * que ya no se envía (RF-53).
 */
data class PasoTransicion(
    val antecedenteId: Id,
    val accion: AccionTransicion,
    val consultaId: Id?,
    val clave: String,
    val campo: CampoFicha?,
    val aviso: String?,
)

/**
 * La transición de lo pendiente de la versión anterior (D15). Solo con el servidor actualizado (RF-56: con el viejo o sin
 * conocer la versión, lo pendiente sigue como está) y solo de pediatría (RF-60). La versión anterior no distinguía «no» de
 * «sin cargar»: una casilla en «no» se manda «sin cargar» y su detalle, si tenía, va al aviso.
 *
 * @param consultaSeEnvia si la consulta del antecedente todavía se envía (abierta y del médico)
 * @param consultaTieneItem si esa consulta ya tiene ítem de personales (en el dispositivo o en la web)
 * @param etiqueta el nombre visible de un campo para el aviso, por categoría y clave
 */
fun transicionPendientesViejos(
    sucios: List<Antecedente>,
    consultaSeEnvia: (Id?) -> Boolean,
    consultaTieneItem: (Id?) -> Boolean,
    version: VersionServidor,
    etiqueta: (String, String) -> String,
): List<PasoTransicion> {
    if (version != VersionServidor.ACTUALIZADO) return emptyList()
    return sucios.filter { it.especialidad == ESPECIALIDAD_PEDIATRIA }.map { a ->
        val nombre = etiqueta(a.categoria, a.clave)
        fun paso(accion: AccionTransicion, campo: CampoFicha? = null, aviso: String? = null) =
            PasoTransicion(a.id, accion, a.consultaId, a.clave, campo, aviso)

        val esNota = a.clave == CamposPediatria.NOTA
        val esTexto = a.categoria == FichaAntecedente.PERSONALES && a.clave == CamposPediatria.ENFERMEDAD_ACTUAL
        val esCasilla = (a.categoria == FichaAntecedente.PERSONALES && a.clave in CamposPediatria.CASILLAS_PERSONALES) ||
            (a.categoria == FichaAntecedente.FAMILIARES && a.clave in CamposPediatria.CASILLAS_FAMILIARES)
        val conDato = a.flag || a.detalle.isNotBlank()
        when {
            esNota -> paso(AccionTransicion.LIMPIAR)
            esTexto && a.detalle.isEmpty() -> paso(AccionTransicion.LIMPIAR)
            !esTexto && !esCasilla -> if (conDato) paso(AccionTransicion.AVISO_Y_LIMPIAR, aviso = textoDelAviso(nombre, a)) else paso(AccionTransicion.LIMPIAR)
            !consultaSeEnvia(a.consultaId) -> paso(AccionTransicion.AVISO_Y_LIMPIAR, aviso = textoDelAviso(nombre, a, esTexto))
            else -> {
                val campo = if (esTexto) CampoFicha(texto = a.detalle) else if (a.flag) {
                    CampoFicha(estado = EstadoCasilla.SI.codigo, detalle = a.detalle)
                } else {
                    CampoFicha(estado = EstadoCasilla.SIN_CARGAR.codigo, detalle = "")
                }
                val aviso = if (!esTexto && !a.flag && a.detalle.isNotBlank()) "$nombre: ${a.detalle}" else null
                when {
                    a.categoria == FichaAntecedente.FAMILIARES -> paso(AccionTransicion.APLICAR_EN_FAMILIARES, campo, aviso)
                    consultaTieneItem(a.consultaId) -> paso(AccionTransicion.APLICAR_EN_ITEM, campo, aviso)
                    else -> paso(AccionTransicion.ESPERAR_NUEVO_ITEM, campo, aviso)
                }
            }
        }
    }
}

private fun textoDelAviso(nombre: String, a: Antecedente, esTexto: Boolean = false): String = when {
    esTexto -> "$nombre: ${a.detalle}"
    a.flag && a.detalle.isNotBlank() -> "$nombre: Sí, ${a.detalle}"
    a.flag -> "$nombre: Sí"
    a.detalle.isNotBlank() -> "$nombre: No, ${a.detalle}"
    else -> "$nombre: No"
}

private const val ESPECIALIDAD_PEDIATRIA = "pediatria"

// ---------------------------------------------------------------- notas no llegadas y avisos (RF-44, RF-53, D5)

/** Los avisos para copiar a la vista y las notas no llegadas que la vigente ya tiene igual. */
data class ResultadoAvisos(val mostrar: List<AvisoParaCopiar>, val yaEstanEnLaWeb: List<AvisoParaCopiar>)

/**
 * Qué avisos para copiar se muestran. Nunca se reenvía nada (D5): se muestran hasta «Ya lo copié».
 * - Los que se comparan con la vigente (notas no llegadas, RF-44): solo con el servidor actualizado y después de leer; se
 *   muestran si difieren de la nota de la ficha vigente (sin contar espacios de los bordes) y, si son iguales, van a
 *   [ResultadoAvisos.yaEstanEnLaWeb] (la web ya la tiene). [vigente] null: el paciente no tiene ficha vigente en la web.
 * - Los demás (detalle de un «no», lo que ya no se envía): siempre.
 */
fun avisosAMostrar(avisos: List<AvisoParaCopiar>, vigente: FichaAntecedente?, version: VersionServidor): ResultadoAvisos {
    val notaVigente = vigente?.campos?.get(CamposPediatria.NOTA)?.texto.orEmpty().trim()
    val mostrar = mutableListOf<AvisoParaCopiar>()
    val yaEstan = mutableListOf<AvisoParaCopiar>()
    for (a in avisos) {
        when {
            !a.compararConVigente -> mostrar += a
            version != VersionServidor.ACTUALIZADO -> Unit
            vigente != null && a.texto.trim() == notaVigente -> yaEstan += a
            else -> mostrar += a
        }
    }
    return ResultadoAvisos(mostrar, yaEstan)
}
