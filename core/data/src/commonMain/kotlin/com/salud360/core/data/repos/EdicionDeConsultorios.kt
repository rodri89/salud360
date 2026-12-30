package com.salud360.core.data.repos

import co.touchlab.kermit.Logger
import com.salud360.core.data.admin.AccionDeCatalogo
import com.salud360.core.data.admin.motivoAlEditarDatos
import com.salud360.core.data.admin.motivoDeTurnosConsultorio
import com.salud360.core.data.admin.nombreDelCuerpo
import com.salud360.core.data.consultorio.DatosNormalizados
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.consultorio.esSinIcono
import com.salud360.core.data.consultorio.estiloTocado
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

// Spec 010, cambio del 2026-12-28 (plan §14.5; RF-57 a RF-60, RF-64 a RF-67): guardar nombre, dirección y teléfono, y el alta
// de un consultorio con su estilo y su ícono en tres pasos. Va aparte de `AgendaTurnosOnline` porque esa ya depende de
// `EstiloDeConsultorios` y el revés sería circular. Todo corre en un scope propio: salir de la pantalla no corta nada
// (RF-15b, RF-64b). Los avisos salen por `EstiloDeConsultorios.avisos`, así los muestran el panel o `App` como los demás.

/** La imagen elegida en el alta (o la que quedó para reintentar). */
class ImagenDelAlta(val nombre: String, val bytes: ByteArray)

/** Todo lo del formulario del alta: los tres datos (el teléfono es obligatorio, como en la 007), el estilo y la imagen. */
data class AltaCompleta(
    val nombre: String,
    val direccion: String,
    val telefono: String,
    val estilo: ValoresDelEstilo,
    val imagen: ImagenDelAlta?,
)

/**
 * Lo que pasó con el alta. Sin [consultorio], falló el paso 1 y el formulario se conserva entero (RF-65, RF-67). Con él,
 * [estiloPendiente] e [imagenPendiente] son lo que falló en los pasos 2 y 3, para abrir el editor con eso como cambio sin
 * guardar (RF-65); quedan null si salió, si no se mandó o si turnos no tiene el pedido (RF-51: no hay reintento).
 * [duplicado]: el paso 1 falló porque turnos ya tiene un activo con ese nombre (quien llamó vuelve a traer el catálogo, 007
 * RF-37).
 */
data class ResultadoDelAlta(
    val consultorio: Consultorio?,
    val reactivado: Boolean,
    val estiloPendiente: ValoresDelEstilo?,
    val imagenPendiente: ImagenDelAlta?,
    val texto: String,
    val ok: Boolean,
    val duplicado: Boolean = false,
)

class EdicionDeConsultorios(
    private val agenda: AgendaTurnosOnline,
    private val estilos: EstiloDeConsultorios,
    private val db: Salud360Db,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val log = Logger.withTag("EdicionConsultorios")

    private val _agregando = MutableStateFlow(false)

    /** RF-64b: un alta en curso («Agregando…»); mientras tanto, otro «Agregar en turnos» no hace nada. */
    val agregando: StateFlow<Boolean> = _agregando

    private val _enCurso = MutableStateFlow<Set<Id>>(emptySet())

    /** RF-14 y RF-64b: los consultorios con datos guardándose o con los pasos 2 y 3 del alta en curso («Guardando…»). */
    val enCurso: StateFlow<Set<Id>> = _enCurso

    private suspend fun consultorio(id: Id): Consultorio? = db.turnosQueries.consultorioPorId(id).uno { it.toModel() }

    /**
     * RF-57 a RF-60: manda los datos normalizados; la copia cambia recién con la respuesta. Avisa «Datos de «<nombre>»
     * guardados en turnos.» (con el nombre que devolvió turnos) o el motivo del rechazo, con el campo marcado.
     */
    fun guardarDatos(id: Id, datos: DatosNormalizados): Deferred<AvisoDeEstilo> = scope.async {
        _enCurso.update { it + id }
        val aviso = try {
            val c = agenda.editarConsultorio(id, datos)
            AvisoDeEstilo(id, AccionDeEstilo.GUARDAR_DATOS, ok = true, texto = "Datos de «${c.nombre}» guardados en turnos.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val motivo = motivoAlEditarDatos(e, consultorio(id)?.nombre ?: datos.nombre)
            AvisoDeEstilo(id, AccionDeEstilo.GUARDAR_DATOS, ok = false, texto = motivo.texto, campoDeDatos = motivo.campo)
        } finally {
            _enCurso.update { it - id }
        }
        estilos.publicar(aviso)
        aviso
    }

    /**
     * RF-64 a RF-67: los tres pasos, cada uno recién con la respuesta del anterior. 1) crea (o reactiva) el consultorio; 2) si
     * el estilo está tocado, lo guarda; 3) si hay imagen, la sube. Si falla el estilo, igual intenta el ícono; si turnos no
     * tiene el pedido del estilo (RF-51), no intenta el ícono. Un solo aviso para todo. Con un alta en curso devuelve null.
     * [alCrear] se llama en cuanto el paso 1 sale bien, antes de los pasos 2 y 3 (el formulario se vacía ahí, RF-64).
     */
    fun agregar(alta: AltaCompleta, alCrear: suspend (Consultorio) -> Unit = {}): Deferred<ResultadoDelAlta>? {
        if (!_agregando.compareAndSet(expect = false, update = true)) return null
        return scope.async {
            try {
                val resultado = tresPasos(alta, alCrear)
                estilos.publicar(
                    AvisoDeEstilo(resultado.consultorio?.id.orEmpty(), AccionDeEstilo.ALTA, ok = resultado.ok, texto = resultado.texto),
                )
                resultado
            } finally {
                _agregando.value = false
            }
        }
    }

    private suspend fun tresPasos(alta: AltaCompleta, alCrear: suspend (Consultorio) -> Unit): ResultadoDelAlta {
        // Paso 1: el alta de la 007, sin cambios.
        val creada = try {
            agenda.crearConsultorio(alta.nombre, alta.direccion, alta.telefono)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val duplicado = (e as? TobbException)?.codigo == "duplicado"
            val existente = (e as? TobbException)?.takeIf { duplicado }?.let { nombreDelCuerpo(it, "consultorio") }
            val texto = motivoDeTurnosConsultorio(e, AccionDeCatalogo.CREAR, existente ?: alta.nombre.trim())
            return ResultadoDelAlta(null, reactivado = false, estiloPendiente = null, imagenPendiente = null, texto = texto, ok = false, duplicado = duplicado)
        }
        val c = creada.consultorio
        // RF-64: el paso 1 salió; quien llamó vacía el formulario ya (un problema suyo no corta los pasos 2 y 3).
        try {
            alCrear(c)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.w(e) { "alCrear de ${c.id}" }
        }
        val nombre = c.nombre
        // Lo que tenía, leído de la fila antes del paso 2 (la reactivación ya la dejó como la informa turnos).
        val previo = consultorio(c.id)
        val teniaEstilo = creada.reactivado && previo?.estiloEstado == Consultorio.ESTILO_PROPIO
        val teniaIcono = creada.reactivado && !esSinIcono(previo?.iconoVersion)

        val fallas = mutableListOf<String>()
        val exitos = mutableListOf<String>()
        var estiloPendiente: ValoresDelEstilo? = null
        var imagenPendiente: ImagenDelAlta? = null
        var sinElPedido = false
        _enCurso.update { it + c.id }
        try {
            // Paso 2: el estilo, solo si se tocó.
            if (estiloTocado(alta.estilo)) {
                val aviso = estilos.guardarEstilo(c.id, alta.estilo, publicar = false).await()
                when {
                    aviso.ok -> exitos += if (teniaEstilo) "Se reemplazó el estilo que tenía." else aviso.texto
                    aviso.texto == AVISO_TURNOS_SIN_EL_PEDIDO_ESTILO -> sinElPedido = true
                    else -> {
                        fallas += "Se agregó «$nombre», pero no se pudo guardar el estilo: ${conPunto(aviso.texto)}"
                        estiloPendiente = alta.estilo
                    }
                }
            }
            // Paso 3: el ícono, si se eligió (y si turnos tiene el pedido).
            val imagen = alta.imagen
            if (imagen != null && !sinElPedido) {
                val aviso = estilos.subirIcono(c.id, imagen.nombre, imagen.bytes, publicar = false).await()
                when {
                    aviso.ok -> exitos += if (teniaIcono) "Se reemplazó el ícono que tenía." else aviso.texto
                    aviso.texto == AVISO_TURNOS_SIN_EL_PEDIDO_ESTILO -> sinElPedido = true
                    else -> {
                        fallas += "Se agregó «$nombre», pero no se pudo guardar el ícono: ${conPunto(aviso.texto)}"
                        imagenPendiente = imagen
                    }
                }
            }
        } finally {
            _enCurso.update { it - c.id }
        }
        if (sinElPedido) fallas += "Se agregó «$nombre», pero este turnos todavía no permite cambiar el estilo o el ícono desde la app"

        val primera = when {
            creada.reactivado -> "Se reactivó «$nombre» con su dirección y su teléfono de antes."
            fallas.isEmpty() -> "Consultorio «$nombre» agregado en turnos."
            else -> null
        }
        val texto = (listOfNotNull(primera) + fallas + exitos).joinToString(" ")
        log.i { "alta de ${c.id}: reactivado=${creada.reactivado} fallas=${fallas.size}" }
        return ResultadoDelAlta(c, creada.reactivado, estiloPendiente, imagenPendiente, texto, ok = fallas.isEmpty())
    }

    private fun conPunto(texto: String): String = texto.trim().let { if (it.endsWith(".")) it else "$it." }
}
