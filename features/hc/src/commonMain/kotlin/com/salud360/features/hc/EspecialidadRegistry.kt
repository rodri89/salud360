package com.salud360.features.hc

import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.hcgeneral.EstadoConfigHc
import com.salud360.core.data.repos.ResultadoDeGuardar
import androidx.compose.runtime.Composable
import com.salud360.core.data.odontologia.EstadoDeEscrituraHc
import com.salud360.core.model.hc.Consulta
import com.salud360.core.data.odontologia.EnvioQueNoSeVe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.koin.core.scope.Scope
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.SeccionDef

/**
 * Contexto que reciben las secciones personalizadas (calendario de vacunas, dibujos, escalas)
 * para leer y escribir datos de la consulta sin conocer la infraestructura.
 */
interface SeccionContext {
    val consultaId: String
    val pacienteId: String
    val especialidad: String
    val soloLectura: Boolean
    /** Edad del paciente en meses a la fecha de la consulta (null si no hay fecha de nacimiento). */
    val edadMeses: Int?
    val sexo: String?
    val vm: ConsultaViewModel

    /**
     * Spec 102 (RF-50): la HC se lee de la web y pasó entera a solo lectura (su definición declara `avisoSoloLecturaConLaWeb`):
     * las secciones no ofrecen carga, edición, baja, marca, subida ni autoguardado, en ninguna consulta. `false` en las demás.
     */
    val soloLecturaDeLaWeb: Boolean get() = false
    fun valor(seccion: String, campo: String): String
    fun setValor(seccion: String, campo: String, valor: String)
}

/** Composable de una sección personalizada. */
typealias SeccionRenderer = @Composable (SeccionDef, SeccionContext) -> Unit

/**
 * Spec 102 (RF-54): la vista que abre «Nueva consulta» en una HC que se lee entera de la web (hoy odontología), sin crear ninguna
 * consulta: recibe el paciente, la definición con la que se muestra la HC (spec 107: solo las secciones del perfil, RF-10, RF-11), las
 * secciones que el médico ocultó para sí en esa HC (spec 107, RF-40) y cómo volver a la historia clínica.
 */
typealias VistaSinConsulta = @Composable (pacienteId: String, resuelta: DefinicionResuelta?, ocultas: Set<String>, alVolver: () -> Unit) -> Unit

/**
 * Spec 104: cómo escribe en la web una HC que se lee de ella (hoy odontología). Lo usan la cabecera de la consulta (RF-30, RF-51)
 * y «Nueva consulta» (RF-10). Lo arma el módulo de la especialidad con lo que tiene registrado la app.
 */
interface EscrituraDeLaHc {
    /** Las secciones que escriben y cuántos envíos faltan de toda la HC del paciente; sin la web, ninguna. */
    fun observar(pacienteId: String): Flow<EstadoDeEscrituraHc>

    /**
     * RF-10: «Nueva consulta» cuando escribe alguna sección: la crea (en el dispositivo y, después, en la web; si hace falta, con la
     * ficha del paciente nuevo, RF-70); null si no se crea nada (sin secciones, DNI que no sirve o más de una ficha): la vista de la 102.
     */
    suspend fun nuevaConsulta(pacienteId: String, medicoId: String): Consulta?

    /** Al abrir la HC del paciente: retoma lo que esperaba un permiso (RF-35). */
    fun alAbrir(pacienteId: String)

    /** El botón «Guardar» de la consulta: manda ya lo pendiente del paciente con su envío de siempre y dice cómo quedó. */
    suspend fun enviarYa(pacienteId: String): ResultadoDeGuardar = ResultadoDeGuardar.GUARDADO

    /**
     * Spec 107 (RF-21, RF-24, RF-33): los envíos rechazados o en conflicto del paciente de secciones que el médico no ve (fuera de su
     * perfil, [resuelta], u ocultas para sí, [ocultas]). Vacía: tocar el contador no hace nada distinto de hoy (las demás HC).
     */
    fun observarEnviosQueNoSeVen(pacienteId: String, resuelta: DefinicionResuelta?, ocultas: Set<String>): Flow<List<EnvioQueNoSeVe>> =
        flowOf(emptyList())

    /**
     * Spec 107 (RF-21, RF-23): la lista que abre el contador con [lista], cada envío con sus acciones de la 104; [medicoId] es el de la
     * consulta (para volver a leer la web). Sin lista propia, nada.
     */
    @Composable
    fun ListaDelContador(pacienteId: String, medicoId: String, lista: List<EnvioQueNoSeVe>, alCerrar: () -> Unit) {
    }
}

/**
 * Spec 107: cómo arma una HC con perfiles la definición del médico con su catálogo y el estado de su configuración (odontología,
 * `resolverDefinicionOdontologia`). Sin armador propio, el de clínica (`resolverDefinicion`).
 */
typealias ArmadorDeDefinicion = (CatalogoHc, EstadoConfigHc) -> DefinicionResuelta

/**
 * Registro de historias clínicas disponibles. Cada módulo de `especialidades` aporta su
 * [EspecialidadDefinition] y, si hace falta, renderizadores de secciones a medida.
 *
 * La definición registrada es fija (nombre, `existe()`); la que arma el perfil del médico para la HC general la da
 * [DefinicionesHc] a partir del [catalogo].
 */
class EspecialidadRegistry(
    definiciones: List<EspecialidadDefinition>,
    renderers: Map<String, SeccionRenderer>,
    catalogos: Map<String, CatalogoHc> = emptyMap(),
    vistasSinConsulta: Map<String, VistaSinConsulta> = emptyMap(),
    /** Spec 104: la escritura de las HC que se leen de la web y escriben (hoy odontología). */
    escrituras: Map<String, EscrituraDeLaHc> = emptyMap(),
    /** Spec 107: el armador propio de las HC con perfiles que no se arman como clínica (hoy odontología). */
    armadores: Map<String, ArmadorDeDefinicion> = emptyMap(),
) {
    private val armadoresPorCodigo = armadores
    private val escriturasPorCodigo = escrituras
    private val porCodigo = definiciones.associateBy { it.codigo }
    private val custom = renderers
    private val catalogosPorCodigo = catalogos
    private val vistas = vistasSinConsulta

    val todas: List<EspecialidadDefinition> get() = porCodigo.values.toList()
    fun definicion(codigo: String): EspecialidadDefinition? = porCodigo[codigo]
    fun nombre(codigo: String): String = porCodigo[codigo]?.nombre ?: codigo
    fun renderer(key: String): SeccionRenderer? = custom[key]
    fun existe(codigo: String) = codigo in porCodigo

    /** Catálogo de secciones de una HC con perfiles (clínica y, spec 107, odontología), o null si es de definición fija. */
    fun catalogo(codigo: String): CatalogoHc? = catalogosPorCodigo[codigo]

    /** La vista sin consulta que aporta la HC (spec 102), o null (todas menos odontología). */
    fun vistaSinConsulta(codigo: String): VistaSinConsulta? = vistas[codigo]

    /** La escritura que aporta la HC (spec 104), o null (todas menos odontología). */
    fun escritura(codigo: String): EscrituraDeLaHc? = escriturasPorCodigo[codigo]

    /** El armador propio de la HC (spec 107), o null: se arma como clínica. */
    fun armador(codigo: String): ArmadorDeDefinicion? = armadoresPorCodigo[codigo]
}

/** Aporte de un módulo de especialidad al registro. */
data class EspecialidadContribution(
    val definicion: EspecialidadDefinition,
    val renderers: Map<String, SeccionRenderer> = emptyMap(),
    /** Con catálogo, la definición de cada médico se arma con su perfil (HC general). */
    val catalogo: CatalogoHc? = null,
    /** Spec 102 (RF-54): «Nueva consulta» abre esta vista, sin crear consulta, mientras la HC se lea entera de la web. */
    val vistaSinConsulta: VistaSinConsulta? = null,
    /** Spec 104: su escritura, armada con lo que tiene registrado la app (Koin). */
    val escritura: (Scope.() -> EscrituraDeLaHc)? = null,
    /**
     * Spec 107: con [catalogo], cómo se arma la definición del médico si no es como clínica. Con armador propio, sin la URL de la
     * HC en el entorno no se usa el perfil: queda la [definicion] fija.
     */
    val armador: ArmadorDeDefinicion? = null,
)
