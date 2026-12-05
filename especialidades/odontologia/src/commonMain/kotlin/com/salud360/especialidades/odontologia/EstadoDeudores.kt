package com.salud360.especialidades.odontologia

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.salud360.core.data.odontologia.Deudor
import com.salud360.core.data.odontologia.TextosDeudores
import com.salud360.core.data.odontologia.fechaParaMostrar
import com.salud360.core.data.odontologia.filtrarDeudores
import com.salud360.core.data.odontologia.textoActualizado
import com.salud360.core.data.odontologia.textoDeMontoDeDeudores
import com.salud360.core.data.odontologia.textoNdeM
import com.salud360.core.data.repos.DestinoDeudor
import com.salud360.core.data.repos.DeudoresRepository
import com.salud360.core.data.repos.EstadoDeudores
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// Deudores de odontología en pantalla (spec 103, T11 y T12): qué se muestra (puro, [vistaDeDeudores]) y el estado de la pantalla
// ([PantallaDeudores]) sobre el repositorio. Lo dibuja `DeudoresScreen`.

const val TEXTO_NO_SE_PUDO_ABRIR = "No se pudo abrir el paciente. Intentá de nuevo."

/** Lo que la pantalla necesita del repositorio (una interfaz para probar sin base). */
interface DatosDeudores {
    val estado: StateFlow<EstadoDeudores>
    val marcas: Flow<Set<Long>>
    suspend fun traer(forzado: Boolean)
    suspend fun alVolver()
    suspend fun abrir(deudor: Deudor): DestinoDeudor
}

class DatosDeudoresDelRepositorio(private val repo: DeudoresRepository, private val medicoId: String) : DatosDeudores {
    override val estado = repo.estado(medicoId)
    override val marcas = repo.observarMarcas(medicoId)
    override suspend fun traer(forzado: Boolean) = repo.traer(medicoId, forzado)
    override suspend fun alVolver() = repo.alVolver(medicoId)
    override suspend fun abrir(deudor: Deudor) = repo.abrir(deudor, medicoId)
}

/** Una fila (RF-12): apellido y nombre, DNI, teléfono, saldo, fecha del último trabajo y la marca de RF-34. Vacío = vacío. */
data class FilaDeudorVista(
    val deudor: Deudor,
    val nombre: String,
    val dni: String,
    val telefono: String,
    val saldo: String,
    val fecha: String,
    val conCambiosSinEnviar: Boolean,
)

/**
 * Lo que se ve: [total] y [cantidad] de todos (RF-15, `null` sin listado), el rótulo (RF-11b), [nDeM] con filtro (RF-21), las
 * filas, [vacio] (RF-16 o sin coincidencias; nunca con un error, RF-40), [tope] (RF-17), y con un error el [motivo] y la fecha
 * de lo guardado (RF-41).
 */
data class VistaDeudores(
    val total: String?,
    val cantidad: String?,
    val rotulo: String,
    val nDeM: String?,
    val filas: List<FilaDeudorVista>,
    val vacio: String?,
    val tope: Boolean,
    val motivo: String?,
    val actualizado: String?,
    val cargando: Boolean,
)

fun vistaDeDeudores(estado: EstadoDeudores, buscado: String, marcas: Set<Long>): VistaDeudores {
    val listado = estado.listado
    val todos = listado?.deudores.orEmpty()
    val filtrados = filtrarDeudores(todos, buscado)
    val conFiltro = buscado.isNotBlank() && listado != null
    val vacio = when {
        listado == null || estado.motivo != null -> null
        todos.isEmpty() -> TextosDeudores.SIN_DEUDORES
        filtrados.isEmpty() -> TextosDeudores.SIN_COINCIDENCIAS
        else -> null
    }
    return VistaDeudores(
        total = listado?.let { "Total adeudado: ${textoDeMontoDeDeudores(it.total)}" },
        cantidad = listado?.let { if (it.cantidad == 1) "1 deudor" else "${it.cantidad} deudores" },
        rotulo = TextosDeudores.DE_TUS_TRABAJOS_REALIZADOS,
        nDeM = if (conFiltro && todos.isNotEmpty()) textoNdeM(filtrados.size, todos.size) else null,
        filas = filtrados.map { d ->
            FilaDeudorVista(
                d, listOf(d.apellido, d.nombre).filter { it.isNotBlank() }.joinToString(", "), d.dni, d.telefono,
                textoDeMontoDeDeudores(d.saldo), d.fechaUltimoTrabajo?.let(::fechaParaMostrar).orEmpty(), d.fichaId in marcas,
            )
        },
        vacio = vacio,
        tope = listado?.incompleta == true,
        motivo = estado.motivo?.texto,
        actualizado = if (estado.motivo != null) listado?.let { textoActualizado(it.actualizado) } else null,
        cargando = estado.cargando,
    )
}

/**
 * El estado de la pantalla: al entrar (también al volver de un paciente) pide el listado con las reglas de RF-33 y RF-43;
 * «Actualizar» lo fuerza; el buscador filtra sin pedir nada (RF-20); tocar un deudor lleva a su destino una sola vez (RF-30 a
 * RF-32).
 */
class PantallaDeudores(private val scope: CoroutineScope, private val datos: DatosDeudores) {
    var buscado by mutableStateOf("")
        private set
    private var estado by mutableStateOf(datos.estado.value)
    private var marcas by mutableStateOf(emptySet<Long>())
    var abriendo by mutableStateOf(false)
        private set
    var aviso by mutableStateOf<String?>(null)
        private set

    val vista: VistaDeudores get() = vistaDeDeudores(estado, buscado, marcas)

    fun iniciar() {
        scope.launch { datos.estado.collect { estado = it } }
        scope.launch { datos.marcas.collect { marcas = it } }
        scope.launch { datos.alVolver() }
    }

    fun buscar(texto: String) {
        buscado = texto
    }

    fun actualizar() {
        scope.launch { datos.traer(forzado = true) }
    }

    fun abrir(deudor: Deudor, alAbrir: (DestinoDeudor) -> Unit) {
        if (abriendo) return
        abriendo = true
        aviso = null
        scope.launch {
            try {
                alAbrir(datos.abrir(deudor))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                aviso = TEXTO_NO_SE_PUDO_ABRIR
            } finally {
                abriendo = false
            }
        }
    }
}
