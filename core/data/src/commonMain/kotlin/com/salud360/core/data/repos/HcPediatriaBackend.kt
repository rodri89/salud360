package com.salud360.core.data.repos

import co.touchlab.kermit.Logger
import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.mappers.toLocalDateOrNull
import com.salud360.core.data.network.hc.HcBloqueAntecedentes
import com.salud360.core.data.network.hc.HcFichaFamiliaresRemota
import com.salud360.core.data.pediatria.AccionTransicion
import com.salud360.core.data.pediatria.CamposPediatria
import com.salud360.core.data.pediatria.VersionServidor
import com.salud360.core.data.pediatria.camposDesdeFormatoViejo
import com.salud360.core.data.pediatria.claveDeVersion
import com.salud360.core.data.pediatria.esDeLaConsulta
import com.salud360.core.data.pediatria.etiquetaDeCampo
import com.salud360.core.data.pediatria.itemDeLaConsulta
import com.salud360.core.data.pediatria.reemplazoAlLeer
import com.salud360.core.data.pediatria.DesarrolloGuardado
import com.salud360.core.data.network.hc.HcDesarrolloPaciente
import com.salud360.core.data.pediatria.CATEGORIA_INTERNACION
import com.salud360.core.data.pediatria.DestinoDeInternacion
import com.salud360.core.data.pediatria.PasoInternacionVieja
import com.salud360.core.data.pediatria.descartarItemVacio
import com.salud360.core.data.pediatria.destinoDeInternacion
import com.salud360.core.data.pediatria.transicionInternacionesViejas
import com.salud360.core.data.pediatria.marcarNoEnviada
import com.salud360.core.data.pediatria.aplicarEstado
import com.salud360.core.data.pediatria.estadoDe
import com.salud360.core.data.pediatria.EstadoCasilla
import com.salud360.core.data.pediatria.transicionPendientesViejos
import com.salud360.core.data.pediatria.versionDesdeRespuesta
import com.salud360.core.data.pediatria.versionDesdeTexto
import com.salud360.core.model.hc.AvisoParaCopiar
import com.salud360.core.model.hc.FichaAntecedente
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import com.salud360.core.data.pediatria.CuerpoAntecedentes
import com.salud360.core.data.pediatria.ParteAEnviar
import com.salud360.core.model.hc.CampoFicha
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.hcgeneral.ResultadoVinculo
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcAbrirConsulta
import com.salud360.core.data.network.hc.HcCerrarConsulta
import com.salud360.core.data.network.hc.HcConsulta
import com.salud360.core.data.network.hc.HcExamenRequest
import com.salud360.core.data.network.hc.HcFotoRemota
import com.salud360.core.data.network.hc.HcLicenciaRemota
import com.salud360.core.data.network.hc.HcPerfilRemoto
import com.salud360.core.data.network.hc.HcLicenciaRequest
import com.salud360.core.data.network.hc.HcRegistro
import com.salud360.core.data.network.hc.HcRegistroRemoto
import com.salud360.core.data.network.hc.HcRegistrosRequest
import com.salud360.core.data.network.hc.HcSeccionesRequest
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.PacientesHcApi
import com.salud360.core.data.network.hc.PacientesHcApiRemota
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.AvisoLicencia
import com.salud360.core.model.auth.Licencia
import com.salud360.core.model.especialidad.SeccionesComunes
import com.salud360.core.model.hc.Antecedente
import com.salud360.core.data.files.mimeDe
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.hc.ExamenFisico
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.hc.SeccionValor
import com.salud360.core.model.newId
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonNull

/**
 * Historia clínica de pediatría contra su propia API (`hc_pediatria`).
 *
 * La API escribe en las mismas tablas que usa la web de pediatría, así que lo que el médico carga acá
 * lo ve en `pediatria.hclinicadigital.com` y al revés.
 *
 * Identidad: se usa el token de turnosonlinebb, que ya tiene la app. Pediatría lo valida contra turnos
 * y resuelve al médico por `users.medico_id_tobb`; no hay un segundo inicio de sesión.
 */
class HcPediatriaBackend internal constructor(
    private val db: Salud360Db,
    private val api: HcApiClient,
    override val especialidad: String,
    pacientesApi: PacientesHcApi,
    /** Dónde se recuerdan la versión del servidor y los topes (spec 011, RF-55); sin él, solo en memoria. */
    private val almacen: AlmacenDeTexto? = null,
    /**
     * Spec 011: el médico de la sesión, para saber si una consulta «se envía» (abierta y suya) en la transición de lo pendiente
     * viejo. `null` (tests anteriores): basta con que esté abierta.
     */
    private val medicoDeLaSesion: (() -> Id?)? = null,
    /** Spec 012: dónde se guardan el bloque `desarrollo_paciente` y las edades de las consultas; sin él, la lectura es la de antes. */
    private val desarrollo: DesarrolloGuardado? = null,
) : HcBackend, EnvioDeFichasAntecedentes, LecturaDeDesarrollo {
    constructor(
        db: Salud360Db, api: HcApiClient, especialidad: String = "pediatria", almacen: AlmacenDeTexto? = null, medicoDeLaSesion: (() -> Id?)? = null,
        desarrollo: DesarrolloGuardado? = null,
    ) : this(db, api, especialidad, PacientesHcApiRemota(api, "pediatria_paciente_id"), almacen, medicoDeLaSesion, desarrollo)

    private val log = Logger.withTag("HcPediatria")
    private val hq get() = db.historiaClinicaQueries
    private val pq get() = db.pacientesQueries

    /** Cartera y vínculo de los pacientes, como en la HC general (spec 002). Los nombres no hacen falta: no da motivos. */
    private val pacientes = PacientesHcRepository(db, PacientesHcApis(mapOf(especialidad to pacientesApi)), emptyMap())

    /** Pacientes ya vinculados a los que, en esta sesión, se les preguntó a pediatría por el sexo (ver [completarSexoDeUnVinculado]). */
    private val preguntadosPorSexo = mutableSetOf<Id>()

    // ------------------------------------------------------------------
    // Spec 011: versión del servidor, topes y errores de lectura de los antecedentes
    // ------------------------------------------------------------------

    private val fq get() = db.fichasAntecedentesQueries
    private var versionEnMemoria: VersionServidor? = null
    private var verificadaEnLaSesion = false
    private var topesEnMemoria: Map<String, Int>? = null
    private val erroresDeAntecedentes = mutableMapOf<Id, String>()

    /** Spec 012 (RF-22): por qué no se pudo leer el bloque del desarrollo madurativo de esa consulta en esta sesión. */
    private val erroresDeDesarrollo = mutableMapOf<Id, String>()

    override fun errorDeDesarrollo(consultaLocalId: Id): String? = erroresDeDesarrollo[consultaLocalId]

    /** La versión del servidor: la de esta sesión o la recordada para este servidor; sin ninguna, desconocida (RF-57). */
    override fun versionDelServidor(): VersionServidor =
        versionEnMemoria ?: versionDesdeTexto(almacen?.leer(claveDeVersion(api.servidor)))

    /** Si una respuesta de esta sesión ya dijo la versión (RF-58). */
    override fun versionVerificadaEnLaSesion(): Boolean = verificadaEnLaSesion

    /** Los topes de los textos que informó la última lectura con el servidor actualizado (RF-8); vacío si nunca hubo. */
    override fun topesDeAntecedentes(): Map<String, Int> = topesEnMemoria
        ?: almacen?.leer(claveDeTopes())?.let { runCatching { jsonDeTopes.decodeFromString(SERIALIZER_TOPES, it) }.getOrNull() }
        ?: emptyMap()

    /** Por qué no se pudo leer el bloque de antecedentes de esa consulta en esta sesión (RF-43); null si se leyó bien. */
    override fun errorDeAntecedentes(consultaLocalId: Id): String? = erroresDeAntecedentes[consultaLocalId]

    /** Toma la versión de una respuesta de pediatría (RF-55): con la marca, actualizado; sin ella, viejo. Un error no dice nada. */
    private fun anotarVersion(respuesta: JsonObject): VersionServidor? = versionDesdeRespuesta(respuesta)?.also(::recordarVersion)

    private fun recordarVersion(version: VersionServidor) {
        versionEnMemoria = version
        verificadaEnLaSesion = true
        almacen?.guardar(claveDeVersion(api.servidor), version.name)
    }

    override suspend fun transicionarPendientesViejos(pacienteId: Id) {
        if (versionDelServidor() == VersionServidor.ACTUALIZADO) transicionDeLoPendienteViejo(pacienteId, ahoraMillis())
    }

    override suspend fun averiguarVersion(consultaLocalId: Id, remotoId: String): VersionServidor {
        traerConsulta(consultaLocalId, remotoId)
        return versionDelServidor()
    }

    override suspend fun enviarAntecedentes(remotoId: String, cuerpo: CuerpoAntecedentes): RespuestaAntecedentes {
        val r = try {
            api.put("consultas/$remotoId/antecedentes", cuerpoJson(cuerpo).toString())
        } catch (e: TobbException) {
            // Sin la marca (o sin la ruta, que da 404 sin código: el `404 no_encontrado` es de la consulta) el servidor es viejo.
            if ((e.status == 503 && e.codigo == CODIGO_NO_DISPONIBLES) || (e.status == 404 && e.codigo == null)) recordarVersion(VersionServidor.VIEJO)
            throw e
        }
        anotarVersion(r)
        val personales = r["personales"] as? JsonObject
        val familiares = r["familiares"] as? JsonObject
        return RespuestaAntecedentes(
            personalesId = (personales?.get("id") as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() },
            numero = (personales?.get("numero") as? JsonPrimitive)?.intOrNull,
            familiaresId = (familiares?.get("id") as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() },
            familiaresVigente = (familiares?.get("vigente") as? JsonPrimitive)?.booleanOrNull,
            noGuardados = api.leerOpcional(SERIALIZER_IDS, r, "no_guardados").orEmpty(),
        )
    }

    /** El cuerpo con la forma exacta del contrato: sin nulos (la API rechaza un `detalle` que no es texto). */
    private fun cuerpoJson(cuerpo: CuerpoAntecedentes) = buildJsonObject {
        fun campo(c: CampoFicha) = buildJsonObject {
            c.estado?.let { put("estado", it) }
            c.detalle?.let { put("detalle", it) }
            c.texto?.let { put("texto", it) }
        }
        fun parte(p: ParteAEnviar) = buildJsonObject {
            p.ref?.let { put("ref", it) }
            put("campos", buildJsonObject { p.campos.forEach { (k, v) -> put(k, campo(v)) } })
            p.nota?.let { put("nota", campo(it)) }
        }
        cuerpo.personales?.let { put("personales", parte(it)) }
        cuerpo.familiares?.let { put("familiares", parte(it)) }
    }

    private fun claveDeTopes() = "pediatria.antecedentes.topes.${api.servidor.trimEnd('/')}"

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    override suspend fun asegurarConsulta(consulta: Consulta): String? {
        if (consulta.remotoId.isNotBlank()) return consulta.remotoId
        val pacienteRemoto = resolverPaciente(consulta.pacienteId) ?: return null
        val cuerpo = HcAbrirConsulta(
            pacienteId = pacienteRemoto,
            tipo = consulta.tipo,
            fecha = fechaTexto(consulta.fecha),
            edadMostrar = consulta.edadMostrar,
        )
        val r = api.post("consultas/abrir", api.cuerpo(HcAbrirConsulta.serializer(), cuerpo))
        val remota = api.leer(HcConsulta.serializer(), r, "consulta")
        val remotoId = remota.id.toString()
        hq.guardarRemotoId(remotoId, consulta.id)
        log.i { "consulta ${consulta.id} creada en pediatría como $remotoId" }
        return remotoId
    }

    override suspend fun enviarSecciones(remotoId: String, secciones: Map<String, Map<String, String>>) {
        if (secciones.isEmpty()) return
        val r = api.put("consultas/$remotoId/secciones", api.cuerpo(HcSeccionesRequest.serializer(), HcSeccionesRequest(secciones)))
        anotarVersion(r)
        // Pediatría todavía no traduce las secciones estructuradas (fase 2) y avisa cuáles ignoró.
        // Se deja constancia: la consulta queda igual en el dispositivo, pero esa parte no está allá.
        val desconocidas = api.leerOpcional(SERIALIZER_IDS, r, "desconocidas").orEmpty()
        if (desconocidas.isNotEmpty()) {
            log.w { "pediatría no guardó ${desconocidas.joinToString()} de la consulta $remotoId: todavía no traduce esas secciones" }
        }
    }

    override suspend fun enviarExamen(remotoId: String, campos: Map<String, String>) {
        if (campos.isEmpty()) return
        api.put("consultas/$remotoId/examen", api.cuerpo(HcExamenRequest.serializer(), HcExamenRequest(campos)))
    }

    override suspend fun enviarRegistros(remotoId: String, registros: List<RegistroClinico>): Map<Id, String> =
        enviarRegistrosConRechazos(remotoId, registros).ids

    override suspend fun enviarRegistrosConRechazos(remotoId: String, registros: List<RegistroClinico>): ResultadoRegistros {
        if (registros.isEmpty()) return ResultadoRegistros(emptyMap(), emptySet())
        val cuerpo = HcRegistrosRequest(
            registros.map {
                HcRegistro(
                    ref = it.id,
                    tipo = it.tipo,
                    id = it.remotoId.ifBlank { null },
                    fecha = it.fecha?.toString(),
                    // Los campos internos (`_item`, `_item_remoto`) no viajan; el ítem va en `item_id` (spec 011, RF-37).
                    campos = it.campos.filterKeys { k -> !k.startsWith("_") },
                    borrado = !it.activo,
                    itemId = it.campos[CAMPO_ITEM]?.let { local -> fq.fichaPorId(local).uno { f -> f.remoto_id } }?.takeIf { r -> r.isNotBlank() },
                )
            },
        )
        val r = api.put("consultas/$remotoId/registros", api.cuerpo(HcRegistrosRequest.serializer(), cuerpo))
        val desconocidos = api.leerOpcional(SERIALIZER_IDS, r, "desconocidos").orEmpty()
        if (desconocidos.isNotEmpty()) {
            log.w { "pediatría no guardó registros de tipo ${desconocidos.joinToString()}: todavía no los traduce" }
        }
        return ResultadoRegistros(
            ids = api.leerOpcional(SERIALIZER_CAMPOS, r, "ids").orEmpty(),
            noGuardados = api.leerOpcional(SERIALIZER_IDS, r, "no_guardados").orEmpty().toSet(),
        )
    }

    override suspend fun enviarEstado(consulta: Consulta, remotoId: String) {
        when (consulta.estado) {
            EstadoConsulta.CERRADA -> {
                val cuerpo = HcCerrarConsulta(fechaTexto(consulta.fecha), consulta.edadMostrar)
                api.post("consultas/$remotoId/cerrar", api.cuerpo(HcCerrarConsulta.serializer(), cuerpo))
            }
            EstadoConsulta.ABIERTA -> api.post("consultas/$remotoId/reabrir")
            EstadoConsulta.ANULADA -> api.pedir(io.ktor.http.HttpMethod.Delete, "consultas/$remotoId")
        }
    }

    override suspend fun traerConsultas(pacienteId: Id, medicoId: Id): List<Consulta> {
        val pacienteRemoto = resolverPaciente(pacienteId) ?: return emptyList()
        val r = api.get("consultas", mapOf("paciente_id" to pacienteRemoto))
        val remotas = api.leerOpcional(ListSerializer(HcConsulta.serializer()), r, "consultas") ?: emptyList()
        val ahora = ahoraMillis()
        val out = mutableListOf<Consulta>()
        for (remota in remotas) {
            val local = hq.consultaPorRemotoId(especialidad, remota.id.toString()).uno { it.toModel() }
            // Una consulta con cambios sin enviar manda ella: no se pisa lo que el médico escribió.
            if (local != null && esSucia(local.id)) { out += local; continue }
            val consulta = Consulta(
                id = local?.id ?: "hcp-c${remota.id}",
                pacienteId = pacienteId,
                medicoId = medicoId,
                especialidad = especialidad,
                tipo = remota.tipo,
                fecha = remota.fecha?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: local?.fecha ?: hoy(),
                estado = runCatching { EstadoConsulta.valueOf(remota.estado) }.getOrDefault(EstadoConsulta.CERRADA),
                edadMostrar = remota.edadMostrar,
                remotoId = remota.id.toString(),
            )
            hq.upsertConsulta(consulta.toRow(ahora, dirty = false))
            out += consulta
        }
        // Spec 012 (RF-12): la edad guardada de cada consulta, para el tramo inicial de las que no tienen hitos.
        desarrollo?.guardarEdades(pacienteRemoto, remotas.mapNotNull { r -> r.edadMeses?.let { r.id.toString() to it } }.toMap())
        return out
    }

    override suspend fun traerConsulta(consultaLocalId: Id, remotoId: String) {
        // Spec 012 (RF-17): el número se toma antes de pedir; si dos lecturas se cruzan, el bloque que queda es el de la pedida última.
        val pedido = desarrollo?.numeroDePedido()
        val r = api.get("consultas/$remotoId")
        val ahora = ahoraMillis()
        // Spec 011 (RF-55): con la marca, el servidor está actualizado y los antecedentes llegan en el bloque `antecedentes`.
        val actualizado = anotarVersion(r) == VersionServidor.ACTUALIZADO

        // Claves ya pendientes de envío: lo que el médico escribió gana siempre sobre lo remoto.
        val pendientes = hq.seccionValoresDirty().lista { "${it.consulta_id}|${it.seccion}|${it.campo}" }.toSet()
        val secciones = api.leerOpcional(SERIALIZER_SECCIONES, r, "secciones") ?: emptyMap()
        for ((seccion, campos) in secciones) {
            if (seccion in CATEGORIAS) continue
            for ((campo, valor) in campos) {
                if ("$consultaLocalId|$seccion|$campo" in pendientes) continue
                hq.upsertSeccionValor(SeccionValor(consultaLocalId, seccion, campo, valor).toRow(ahora, dirty = false))
            }
        }
        if (desarrollo != null && pedido != null) aplicarDesarrollo(consultaLocalId, remotoId, r, secciones, pedido, ahora)
        // Los antecedentes ya no se vuelcan en `antecedente` (un valor por clave mezclaba los ítems de varias consultas).
        if (actualizado) {
            aplicarBloqueDeAntecedentes(consultaLocalId, r, ahora)
        } else {
            guardarLeidosDeServidorViejo(consultaLocalId, secciones, ahora)
        }

        val examen = api.leerOpcional(SERIALIZER_CAMPOS, r, "examen_fisico")
        if (!examen.isNullOrEmpty() && !examenPendiente(consultaLocalId)) {
            val local = hq.examenFisicoDeConsulta(consultaLocalId).uno { it.toModel() }
            hq.upsertExamenFisico(desdeCampos(consultaLocalId, examen, local).toRow(ahora, dirty = false))
        }

        // Después del bloque de antecedentes: una internación señala su ítem por el id local de la ficha.
        val registros = api.leerOpcional(ListSerializer(HcRegistroRemoto.serializer()), r, "registros").orEmpty()
        if (registros.isNotEmpty()) guardarRegistros(consultaLocalId, registros, ahora)

        // Después de los registros: una foto de un examen cuelga de su fila, que tiene que estar.
        val fotos = api.leerOpcional(ListSerializer(HcFotoRemota.serializer()), r, "fotos").orEmpty()
        if (fotos.isNotEmpty()) guardarArchivos(consultaLocalId, fotos, ahora)
    }

    /**
     * Spec 011 (RF-9, RF-17, RF-22, RF-48 a RF-50, RF-59): el bloque `antecedentes` reemplaza la copia del paciente en
     * `ficha_antecedente` con las reglas de [reemplazoAlLeer]; lo leído entra sin pendientes. Si el bloque falta o no se entiende,
     * no se toca la copia y la sección lo dice (RF-43); el resto de la consulta sigue igual. Después, la transición de lo
     * pendiente de la versión anterior (RF-51 a RF-53).
     */
    private suspend fun aplicarBloqueDeAntecedentes(consultaLocalId: Id, r: JsonObject, ahora: Long) {
        val consulta = hq.consultaPorId(consultaLocalId).uno { it.toModel() } ?: return
        val bloque = try {
            api.leer(HcBloqueAntecedentes.serializer(), r, "antecedentes")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w { "no se entendió el bloque de antecedentes de la consulta ${consulta.remotoId}: ${e.message}" }
            erroresDeAntecedentes[consultaLocalId] = "No se pudieron leer los antecedentes de pediatría de esta consulta."
            return
        }
        erroresDeAntecedentes.remove(consultaLocalId)
        topesEnMemoria = bloque.topes
        almacen?.guardar(claveDeTopes(), jsonDeTopes.encodeToString(SERIALIZER_TOPES, bloque.topes))

        val consultasLocales = mutableMapOf<String, Id?>()
        suspend fun localDe(remota: String): Id? = consultasLocales.getOrPut(remota) {
            if (remota.isBlank()) null else hq.consultaPorRemotoId(especialidad, remota).uno { it.id }
        }
        val leidas = bloque.personales.map { item ->
            FichaAntecedente(
                id = "hcp-a${item.id}", pacienteId = consulta.pacienteId, especialidad = especialidad, categoria = FichaAntecedente.PERSONALES,
                consultaId = localDe(item.consultaId) ?: consultaLocalId.takeIf { item.deEstaConsulta }, consultaRemota = item.consultaId,
                remotoId = item.id, numero = item.numero, fecha = item.fecha.toLocalDateOrNull(), origen = FichaAntecedente.ORIGEN_WEB,
                campos = item.campos,
            )
        } + listOfNotNull(
            bloque.familiares.vigente?.let { fichaFamiliares(it, FichaAntecedente.ROL_VIGENTE, consulta.pacienteId, localDe(it.consultaId)) },
            bloque.familiares.propia?.let { fichaFamiliares(it, FichaAntecedente.ROL_PROPIA, consulta.pacienteId, consultaLocalId) },
        )
        val locales = fq.fichasDePaciente(consulta.pacienteId, especialidad).lista { it.toModel() }
        val cambios = reemplazoAlLeer(consulta.pacienteId, locales, leidas)
        cambios.borrar.forEach { fq.eliminarFicha(it) }
        cambios.guardar.forEach { fq.upsertFichaAntecedente(it.toRow(ahora, dirty = false)) }
        cambios.pendientesActualizados.forEach { fq.upsertFichaAntecedente(it.toRow(ahora, dirty = true)) }
        descartarItemsVaciosQueYaNoSeEnvian(consulta.pacienteId)

        transicionDeLoPendienteViejo(consulta.pacienteId, ahora)
    }

    /**
     * RF-34: el ítem de «Nuevo ítem» que sigue vacío se conserva solo mientras su consulta siga abierta y se envíe desde esta sesión;
     * si se cerró, se anuló o es de otro médico (cambió el de la sesión), se descarta al leer. Como está vacío, no se pierde nada.
     */
    private suspend fun descartarItemsVaciosQueYaNoSeEnvian(pacienteId: Id) {
        for (f in fq.fichasDePaciente(pacienteId, especialidad).lista { it.toModel() }) {
            if (f.categoria != FichaAntecedente.PERSONALES) continue
            val c = f.consultaId?.let { id -> hq.consultaPorId(id).uno { it.toModel() } }
            if (descartarItemVacio(f, abierta = c?.estado == EstadoConsulta.ABIERTA, seEnvia = c != null && seEnviaEnLaSesion(c))) fq.eliminarFicha(f.id)
        }
    }

    /**
     * Spec 012 (RF-16 a RF-19, RF-21, RF-22): la edad guardada de la consulta y el bloque `desarrollo_paciente`, en
     * `DesarrolloGuardado` (nunca `dirty`). Sin el bloque (servidor sin actualizar), nada más: como hoy. Un bloque que no se
     * entiende se informa y no toca lo guardado. Solo con el bloque leído bien se quitan de la copia de esta consulta los
     * hitos y la observación que la web ya no tiene, salvo lo pendiente de envío.
     */
    private suspend fun aplicarDesarrollo(
        consultaLocalId: Id, remotoId: String, r: JsonObject, secciones: Map<String, Map<String, String>>, pedido: Long, ahora: Long,
    ) {
        val guardado = desarrollo ?: return
        val consulta = runCatching { api.leerOpcional(HcConsulta.serializer(), r, "consulta") }.getOrNull()
        val ficha = consulta?.pacienteId ?: return
        consulta.edadMeses?.let { guardado.guardarEdades(ficha, mapOf(remotoId to it)) }
        if (!r.containsKey(CLAVE_DESARROLLO_PACIENTE)) {
            erroresDeDesarrollo.remove(consultaLocalId)
            return
        }
        val bloque = try {
            api.leer(HcDesarrolloPaciente.serializer(), r, CLAVE_DESARROLLO_PACIENTE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w { "no se entendió el desarrollo madurativo del paciente en la consulta $remotoId: ${e.message}" }
            erroresDeDesarrollo[consultaLocalId] = "No se pudo leer el desarrollo madurativo del paciente en la web."
            return
        }
        erroresDeDesarrollo.remove(consultaLocalId)
        guardado.guardarBloque(ficha, pedido, bloque)
        // Bajas (RF-19): lo que la web ya no tiene para esta consulta y no está pendiente.
        val enLaWeb = secciones[SECCION_DESARROLLO]?.keys.orEmpty()
        hq.camposDeSeccionDeConsulta(consultaLocalId, SECCION_DESARROLLO).lista { it }
            .filter { it.dirty == 0L && it.campo !in enLaWeb }
            .forEach { hq.borrarSeccionValorSinPendiente(ahora, consultaLocalId, SECCION_DESARROLLO, it.campo) }
    }

    private fun fichaFamiliares(f: HcFichaFamiliaresRemota, rol: String, pacienteId: Id, consultaLocal: Id?) = FichaAntecedente(
        id = "hcp-f${rol.first()}${f.id}", pacienteId = pacienteId, especialidad = especialidad, categoria = FichaAntecedente.FAMILIARES,
        consultaId = consultaLocal, consultaRemota = f.consultaId, remotoId = f.id, origen = FichaAntecedente.ORIGEN_WEB, rol = rol,
        campos = f.campos + listOfNotNull(f.nota?.let { CamposPediatria.NOTA to it }),
    )

    /**
     * Spec 011 (RF-51 a RF-53, D15): lo que la versión anterior dejó pendiente en `antecedente` pasa al ítem de su consulta, a su
     * ficha de familiares (que nace como copia de la vigente) o a los avisos para copiar, y deja de estar pendiente ahí. Lo de
     * personales de una consulta que se envía y todavía no tiene ítem queda pendiente hasta «Nuevo ítem» (RF-52).
     */
    private suspend fun transicionDeLoPendienteViejo(pacienteId: Id, ahora: Long) {
        val sucios = hq.antecedentesDirty().lista { it }
            .filter { it.paciente_id == pacienteId && it.especialidad == especialidad && it.deleted == 0L }
            .map { it.toModel() }
        if (sucios.isNotEmpty()) transicionDeAntecedentesViejos(pacienteId, sucios, ahora)
        transicionDeInternacionesViejas(pacienteId, ahora)
    }

    /** «Se envía»: abierta y del médico de la sesión (como el envío diferido, spec 008 RF-29). */
    private fun seEnviaEnLaSesion(c: Consulta): Boolean =
        c.estado == EstadoConsulta.ABIERTA && (medicoDeLaSesion == null || medicoDeLaSesion.invoke() == c.medicoId)

    /**
     * Corrección de la validación (RF-52, RF-53): las internaciones pendientes de la versión anterior, que no tienen ítem, se cuelgan
     * del ítem creado con «Nuevo ítem» de una consulta que se envía (y salen con él, con su `item_id`); si la consulta todavía no lo
     * tiene, esperan; si ninguna se envía, van al aviso para copiar y dejan de estar pendientes. Nunca salen sin ítem.
     */
    private suspend fun transicionDeInternacionesViejas(pacienteId: Id, ahora: Long) {
        val fichas = fq.fichasDePaciente(pacienteId, especialidad).lista { it.toModel() }
        val porId = fichas.associateBy { it.id }
        val viejas = hq.registrosDirty().lista { it.toModel() }.filter {
            it.pacienteId == pacienteId && it.especialidad == especialidad && it.tipo == CATEGORIA_INTERNACION && it.activo &&
                destinoDeInternacion(it, porId) == DestinoDeInternacion.DeLaVersionAnterior
        }
        if (viejas.isEmpty()) return
        val queSeEnvian = hq.consultasDePaciente(pacienteId, especialidad).lista { it.toModel() }.filter(::seEnviaEnLaSesion)
        val items = fichas.filter { it.categoria == FichaAntecedente.PERSONALES && it.origen == FichaAntecedente.ORIGEN_APP }
        val pasos = transicionInternacionesViejas(viejas, queSeEnvian) { c -> itemDeLaConsulta(items, c.id, c.remotoId) }
        for (paso in pasos) {
            val r = viejas.first { it.id == paso.registroId }
            when (paso) {
                is PasoInternacionVieja.Adjuntar -> {
                    hq.upsertRegistro(r.copy(campos = r.campos + (CAMPO_ITEM to paso.itemId)).toRow(ahora))
                    // Como cuando la pantalla agrega una internación (RF-37, RF-39): el ítem pasa a «Internaciones: Sí» y tocado, deja de
                    // estar vacío, se envía y obtiene su id en la web; recién entonces sale la internación, con ese `item_id`.
                    val item = fq.fichaPorId(paso.itemId).uno { it.toModel() } ?: continue
                    if (estadoDe(item, CamposPediatria.INTERNACIONES) != EstadoCasilla.SI || CamposPediatria.INTERNACIONES !in item.tocados) {
                        fq.upsertFichaAntecedente(aplicarEstado(item, CamposPediatria.INTERNACIONES, EstadoCasilla.SI).toRow(ahora, dirty = true))
                    }
                }
                is PasoInternacionVieja.AvisoYLimpiar -> {
                    fq.insertarAviso(AvisoParaCopiar("transicion-int-${r.id}", pacienteId, especialidad, AvisoParaCopiar.PENDIENTE_ANTERIOR, paso.texto, compararConVigente = false, creadoEn = ahora).toRow())
                    // Deja de estar pendiente y queda marcada: en «Otras internaciones» se ve como no enviada (la marca no viaja).
                    hq.upsertRegistro(marcarNoEnviada(r).toRow(ahora, dirty = false))
                }
                is PasoInternacionVieja.Esperar -> Unit
            }
        }
    }

    private suspend fun transicionDeAntecedentesViejos(pacienteId: Id, sucios: List<Antecedente>, ahora: Long) {
        val abiertas = sucios.mapNotNull { it.consultaId }.distinct().filter { id ->
            val c = hq.consultaPorId(id).uno { it.toModel() }
            c != null && seEnviaEnLaSesion(c)
        }.toSet()
        val fichas = fq.fichasDePaciente(pacienteId, especialidad).lista { it.toModel() }.associateBy { it.id }.toMutableMap()
        val pasos = transicionPendientesViejos(
            sucios,
            consultaSeEnvia = { it != null && it in abiertas },
            consultaTieneItem = { cid -> itemDeLaConsulta(fichas.values.filter { it.categoria == FichaAntecedente.PERSONALES }, cid, "") != null },
            version = VersionServidor.ACTUALIZADO,
            etiqueta = ::etiquetaDeCampo,
        )
        val tocadas = mutableSetOf<Id>()
        for (paso in pasos) {
            when (paso.accion) {
                AccionTransicion.APLICAR_EN_ITEM, AccionTransicion.APLICAR_EN_FAMILIARES -> {
                    val categoria = if (paso.accion == AccionTransicion.APLICAR_EN_ITEM) FichaAntecedente.PERSONALES else FichaAntecedente.FAMILIARES
                    val destino = destinoDeLaTransicion(fichas.values, categoria, paso.consultaId, pacienteId) ?: continue
                    val campo = paso.campo ?: continue
                    fichas[destino.id] = destino.copy(campos = destino.campos + (paso.clave to campo), tocados = destino.tocados + paso.clave)
                    tocadas += destino.id
                    paso.aviso?.let { avisar(paso.antecedenteId, pacienteId, AvisoParaCopiar.DETALLE_DE_NO, it, ahora) }
                    hq.limpiarAntecedente(paso.antecedenteId)
                }
                AccionTransicion.AVISO_Y_LIMPIAR -> {
                    paso.aviso?.let { avisar(paso.antecedenteId, pacienteId, AvisoParaCopiar.PENDIENTE_ANTERIOR, it, ahora) }
                    hq.limpiarAntecedente(paso.antecedenteId)
                }
                AccionTransicion.LIMPIAR -> hq.limpiarAntecedente(paso.antecedenteId)
                AccionTransicion.ESPERAR_NUEVO_ITEM -> Unit
            }
        }
        tocadas.forEach { id -> fichas[id]?.let { fq.upsertFichaAntecedente(it.toRow(ahora, dirty = true)) } }
    }

    /** El ítem de la consulta, o su ficha propia de familiares (si no hay, una de la app copiada de la vigente). */
    private suspend fun destinoDeLaTransicion(fichas: Collection<FichaAntecedente>, categoria: String, consultaId: Id?, pacienteId: Id): FichaAntecedente? {
        val consulta = consultaId?.let { hq.consultaPorId(it).uno { c -> c.toModel() } } ?: return null
        val deLaCategoria = fichas.filter { it.categoria == categoria }
        if (categoria == FichaAntecedente.PERSONALES) return itemDeLaConsulta(deLaCategoria, consulta.id, consulta.remotoId)
        deLaCategoria.firstOrNull { it.rol == FichaAntecedente.ROL_PROPIA && esDeLaConsulta(it, consulta.id, consulta.remotoId) }?.let { return it }
        val vigente = deLaCategoria.firstOrNull { it.rol == FichaAntecedente.ROL_VIGENTE }
        return FichaAntecedente(
            id = newId(), pacienteId = pacienteId, especialidad = especialidad, categoria = FichaAntecedente.FAMILIARES,
            consultaId = consulta.id, consultaRemota = consulta.remotoId, origen = FichaAntecedente.ORIGEN_APP, rol = FichaAntecedente.ROL_PROPIA,
            campos = vigente?.campos.orEmpty(),
        )
    }

    private suspend fun avisar(antecedenteId: Id, pacienteId: Id, origen: String, texto: String, ahora: Long) {
        fq.insertarAviso(AvisoParaCopiar("transicion-$antecedenteId", pacienteId, especialidad, origen, texto, compararConVigente = false, creadoEn = ahora).toRow())
    }

    /**
     * Spec 011 (RF-56): con un servidor viejo, lo de antecedentes de esta consulta se guarda aparte, tal como vino, solo para
     * mostrarlo en ella: no se mezcla con la copia ni con `antecedente`, y no borra nada. La próxima lectura con el servidor
     * actualizado lo reemplaza.
     */
    private suspend fun guardarLeidosDeServidorViejo(consultaLocalId: Id, secciones: Map<String, Map<String, String>>, ahora: Long) {
        val consulta = hq.consultaPorId(consultaLocalId).uno { it.toModel() } ?: return
        for ((seccion, categoria) in CATEGORIAS) {
            val id = "hcp-vieja-$categoria-$consultaLocalId"
            val valores = secciones[seccion]
            if (valores.isNullOrEmpty()) {
                fq.eliminarFicha(id)
                continue
            }
            val ficha = FichaAntecedente(
                id = id, pacienteId = consulta.pacienteId, especialidad = especialidad, categoria = categoria, consultaId = consultaLocalId,
                consultaRemota = consulta.remotoId, origen = FichaAntecedente.ORIGEN_WEB, rol = FichaAntecedente.ROL_LEIDA_SERVIDOR_VIEJO,
                campos = camposDesdeFormatoViejo(categoria, valores),
            )
            fq.upsertFichaAntecedente(ficha.toRow(ahora, dirty = false))
        }
    }

    /**
     * Adjuntos que ya están en pediatría: los que subió la web, otro dispositivo, o este mismo antes de
     * reinstalar. Se crea la fila local sin archivo —`ruta_local` en null— y el contenido se baja recién
     * cuando hay que mostrarlo, porque una consulta con diez fotos no puede costar diez descargas al
     * abrirla. Lo que todavía no se pudo enviar no se toca.
     */
    private suspend fun guardarArchivos(consultaLocalId: Id, remotas: List<HcFotoRemota>, ahora: Long) {
        val consulta = hq.consultaPorId(consultaLocalId).uno { it.toModel() } ?: return
        val locales = hq.archivosDePacienteTodos(consulta.pacienteId).lista { it.toModel() }
        val pendientes = hq.archivosDirty().lista { it.id }.toSet()
        for (remota in remotas) {
            val local = locales.firstOrNull { it.remotoId == remota.id }
            if (local != null && local.id in pendientes) continue

            // Las que cuelgan de una lista necesitan su fila; sin ella no habría dónde mostrarlas.
            val registroId = if (remota.tipo in TIPOS_DE_REGISTRO) {
                hq.registrosDePacienteTodos(consulta.pacienteId, especialidad).lista { it.toModel() }
                    .firstOrNull { it.remotoId == remota.padreId }?.id
                    ?: continue
            } else {
                null
            }
            val nombre = remota.nombre.ifBlank { "adjunto" }
            val archivo = (local ?: Archivo(newId(), consulta.pacienteId, null, registroId, seccionDe(remota.tipo), nombre, mimeDe(nombre)))
                .copy(
                    consultaId = local?.consultaId ?: consultaDeFoto(remota, consultaLocalId),
                    registroId = local?.registroId ?: registroId,
                    nombre = nombre,
                    mime = mimeDe(nombre),
                    urlRemota = remota.url,
                    remotoId = remota.id,
                )
            hq.upsertArchivo(archivo.toRow(ahora, dirty = false))
        }
    }

    /** En qué sección de la app se muestra un adjunto según el tipo con el que lo guarda pediatría. */
    private fun seccionDe(tipo: String): String = when (tipo) {
        in TIPOS_DE_REGISTRO -> "registro"
        "neonatales" -> "neonatales"
        "familigrama" -> "familigrama"
        else -> SeccionesComunes.FOTOS
    }

    /** La consulta del dispositivo donde se subió, o null si esa consulta no está acá. */
    private suspend fun consultaDeFoto(remota: HcFotoRemota, consultaLocalId: Id): Id? {
        val origen = remota.consultaId.takeIf { it.isNotBlank() && it != "0" } ?: return consultaLocalId
        return hq.consultaPorRemotoId(especialidad, origen).uno { it.id }
    }

    /**
     * Filas de las listas que vienen de pediatría. Se emparejan por el id remoto: la que ya está en el
     * dispositivo se actualiza y la que no, se crea. Lo que todavía no se pudo enviar no se toca.
     */
    private suspend fun guardarRegistros(consultaLocalId: Id, remotos: List<HcRegistroRemoto>, ahora: Long) {
        val consulta = hq.consultaPorId(consultaLocalId).uno { it.toModel() } ?: return
        val pendientes = hq.registrosDirty().lista { it.id }.toSet()
        val locales = hq.registrosDePacienteTodos(consulta.pacienteId, especialidad).lista { it.toModel() }
        for (remoto in remotos) {
            val local = locales.firstOrNull { it.remotoId == remoto.id && it.tipo == remoto.tipo }
            if (local != null && local.id in pendientes) continue
            val registro = (local ?: RegistroClinico(newId(), consulta.pacienteId, consultaLocalId, especialidad, remoto.tipo))
                .copy(
                    consultaId = local?.consultaId ?: consultaDeOrigen(remoto, consultaLocalId),
                    fecha = remoto.fecha?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: local?.fecha,
                    campos = remoto.campos + itemDeLaInternacion(remoto),
                    remotoId = remoto.id,
                )
            hq.upsertRegistro(registro.toRow(ahora, dirty = false))
        }
    }

    /**
     * Spec 011 (RF-35): de qué ítem de personales cuelga una internación. `_item_remoto` es el id del ítem en la web y `_item` el
     * de su ficha en el dispositivo; si el ítem no está entre los del paciente (por ejemplo, de una consulta dada de baja), va
     * solo el remoto y la pantalla la muestra en «Otras internaciones». Sin `item_id` (servidor viejo), nada.
     */
    private suspend fun itemDeLaInternacion(remoto: HcRegistroRemoto): Map<String, String> {
        if (remoto.itemId.isBlank()) return emptyMap()
        val local = fq.fichaPorRemotoId(especialidad, FichaAntecedente.PERSONALES, remoto.itemId).uno { it.id }
        return mapOf(CAMPO_ITEM_REMOTO to remoto.itemId) + listOfNotNull(local?.let { CAMPO_ITEM to it })
    }

    /**
     * En qué consulta del dispositivo se pidió este registro.
     *
     * Los exámenes complementarios y las interconsultas llegan **acumulativos**: al leer una consulta
     * viene también lo que se pidió en las anteriores, porque el estudio se pide una vez y el resultado
     * aparece semanas después. Guardarlos todos con la consulta que se está abriendo los haría pasar por
     * propios de ella, y el médico los vería como si los hubiera pedido hoy.
     *
     * Si la consulta de origen no está en este dispositivo —el médico nunca la abrió acá— queda en null,
     * que es como se guardan los registros que son del paciente y no de una consulta. La pantalla los
     * muestra igual, marcados como anteriores.
     */
    private suspend fun consultaDeOrigen(remoto: HcRegistroRemoto, consultaLocalId: Id): Id? {
        val origen = remoto.consultaId.takeIf { it.isNotBlank() && it != "0" } ?: return consultaLocalId
        val local = hq.consultaPorRemotoId(especialidad, origen).uno { it.id }
        return local
    }

    // ------------------------------------------------------------------
    // Pacientes
    // ------------------------------------------------------------------

    /**
     * Id del paciente en pediatría. Si todavía no se conoce, se lo resuelve mandando la ficha completa:
     * pediatría lo busca por su vínculo con turnos o por documento, y lo crea si hace falta.
     * El vínculo queda guardado para no repetir la llamada.
     *
     * Lo hace [PacientesHcRepository], igual que para la HC general. Para el motor de envío no cambia
     * nada: null si el paciente no está en el dispositivo y, si no queda vinculado, la [TobbException]
     * con el mismo status y código que manda pediatría (con un documento que no sirve ya no se pide:
     * se arma acá, con el mensaje de RF-12).
     *
     * Pediatría devuelve también el sexo, que turnos no tiene: si la ficha local no lo tiene se completa con ese
     * (nunca se pisa uno ya cargado). Ver [completarSexoLocal] y [completarSexoDeUnVinculado].
     */
    suspend fun resolverPaciente(pacienteId: Id): Long? =
        when (val r = pacientes.vinculo(pacienteId, especialidad) { ficha -> completarSexoLocal(pacienteId, ficha.sexo) }) {
            is ResultadoVinculo.Vinculado -> {
                completarSexoDeUnVinculado(pacienteId)
                r.fichaId
            }
            is ResultadoVinculo.NoSePudo ->
                if (r.error.codigo == PacientesHcRepository.PACIENTE_NO_ESTA) null else throw r.error
            is ResultadoVinculo.DocumentoInvalido -> throw TobbException(422, "dni_invalido", r.mensaje)
            is ResultadoVinculo.ElegirFicha ->
                throw TobbException(409, "paciente_ambiguo", "Hay más de una ficha con ese documento en pediatría", candidatos = r.candidatas)
            is ResultadoVinculo.FichaDeOtroPaciente -> throw TobbException(409, "paciente_ya_vinculado", r.mensaje)
            // Solo pasa al elegir una ficha, que el motor no hace.
            ResultadoVinculo.FichaNoElegible -> throw TobbException(422, "ficha_no_elegible", "La ficha elegida no corresponde")
        }

    /**
     * El paciente ya vinculado con pediatría no se vuelve a resolver, pero si su ficha local no tiene sexo (las de
     * turnos nacen así) se le pregunta a pediatría **una sola vez por sesión de la app**: si allá tampoco está, no
     * se insiste en cada apertura. Es solo un complemento: cualquier falla (sin red, un rechazo) se anota y no
     * impide seguir con el id que ya se conoce. El vínculo guardado manda aunque la respuesta traiga otro id.
     */
    private suspend fun completarSexoDeUnVinculado(pacienteId: Id) {
        val p = pq.pacientePorId(pacienteId).uno { it.toModel() } ?: return
        if (p.sexo != null || !preguntadosPorSexo.add(pacienteId)) return
        try {
            completarSexoLocal(pacienteId, pacientes.sexoDelServidor(pacienteId, especialidad))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.w { "no se pudo completar el sexo desde pediatría: ${(e as? TobbException)?.codigo ?: e::class.simpleName}" }
        }
    }

    /**
     * Completa SOLO el sexo de la ficha local con el de pediatría, si la ficha no tiene ninguno y el de allá es
     * reconocible (ver [sexoDesdeHc] y [completarSexo]). No toca los demás datos ni el `dirty`: el dato lo tiene
     * pediatría, así que no es un cambio del médico que haya que enviar; si la ficha ya estaba pendiente por otra
     * edición, sigue pendiente. Se lee la fila de nuevo acá para no pisar una edición hecha mientras se esperaba.
     */
    private suspend fun completarSexoLocal(pacienteId: Id, sexoHc: String?) {
        val desdeHc = sexoDesdeHc(sexoHc) ?: return
        val fila = pq.pacientePorId(pacienteId).uno { it } ?: return
        val actual = fila.toModel().sexo
        val nuevo = completarSexo(actual, desdeHc)
        if (nuevo == actual) return
        pq.upsertPaciente(fila.copy(sexo = nuevo?.name, updated_at = ahoraMillis()))
    }


    // ------------------------------------------------------------------
    // Apoyo
    // ------------------------------------------------------------------

    private suspend fun esSucia(consultaId: Id): Boolean =
        hq.consultasDirty().lista { it.id }.contains(consultaId)

    private suspend fun examenPendiente(consultaId: Id): Boolean =
        hq.examenesFisicosDirty().lista { it.consulta_id }.contains(consultaId)

    /** Arma el examen físico local a partir de los campos que informa pediatría, conservando el resto. */
    private fun desdeCampos(consultaId: Id, campos: Map<String, String>, actual: ExamenFisico?): ExamenFisico {
        val base = actual ?: ExamenFisico(consultaId)
        return base.copy(
            consultaId = consultaId,
            peso = campos["peso"] ?: base.peso,
            pesoPercentil = campos["peso_percentil"] ?: base.pesoPercentil,
            talla = campos["talla"] ?: base.talla,
            tallaPercentil = campos["talla_percentil"] ?: base.tallaPercentil,
            imc = campos["imc"] ?: base.imc,
            imcPercentil = campos["imc_percentil"] ?: base.imcPercentil,
            perimetroCefalico = campos["perimetro_cefalico"] ?: base.perimetroCefalico,
            perimetroCefalicoPercentil = campos["perimetro_cefalico_percentil"] ?: base.perimetroCefalicoPercentil,
            tensionArterial = campos["tension_arterial"] ?: base.tensionArterial,
            ipd = campos["ipd"] ?: base.ipd,
            nota = campos["nota"] ?: base.nota,
        )
    }

    // ------------------------------------------------------------------
    // Archivos adjuntos
    // ------------------------------------------------------------------

    override suspend fun subirArchivo(remotoId: String, archivo: Archivo, bytes: ByteArray): String? {
        val tipo = tipoDeArchivo(archivo) ?: run {
            log.w { "pediatría no acepta adjuntos en '${archivo.seccion}': la foto queda solo en el dispositivo" }
            return null
        }
        val campos = mutableMapOf("tipo" to tipo, "ref" to archivo.id)
        // Las fotos de una lista cuelgan de su fila, que tiene que estar del otro lado primero. El
        // motor manda los registros antes que los archivos, así que si falta es que ese envío falló.
        if (tipo in TIPOS_DE_REGISTRO) {
            val padre = archivo.registroId?.let { hq.registroPorId(it).uno { r -> r.remoto_id } }.orEmpty()
            if (padre.isBlank()) {
                throw TobbException(0, "padre_sin_enviar", "La fila de la que cuelga el adjunto todavía no llegó a pediatría")
            }
            campos["padre_id"] = padre
        }
        val r = api.subir("consultas/$remotoId/fotos", campos, archivo.nombre, archivo.mime, bytes)
        return api.leerOpcional(SERIALIZER_CAMPOS, r, "ids")?.get(archivo.id)
    }

    override suspend fun borrarArchivo(remotoId: String, archivo: Archivo) {
        val tipo = tipoDeArchivo(archivo) ?: return
        if (archivo.remotoId.isBlank()) return
        api.pedir(
            HttpMethod.Delete,
            "fotos/$tipo/${archivo.remotoId}",
            mapOf("consulta_id" to remotoId),
        )
    }

    override suspend fun bajarArchivo(remotoId: String, archivo: Archivo): ByteArray? {
        val tipo = tipoDeArchivo(archivo) ?: return null
        if (archivo.remotoId.isBlank()) return null
        return runCatching {
            api.descargar("fotos/$tipo/${archivo.remotoId}/archivo", mapOf("consulta_id" to remotoId))
        }.getOrElse {
            log.w(it) { "no se pudo bajar el adjunto ${archivo.nombre}" }
            null
        }
    }

    // ------------------------------------------------------------------
    // Cartera del médico
    // ------------------------------------------------------------------

    /**
     * Atajo a la cartera del médico en pediatría ([PacientesHcRepository.traerCartera]), para
     * `HcCarteraE2ETest`. La app la pide con [PacientesHcRepository.sincronizarCarteras].
     */
    override suspend fun traerPacientes(medicoId: Id): Int = pacientes.traerCartera(medicoId, especialidad)

    // ------------------------------------------------------------------
    // Licencias
    // ------------------------------------------------------------------

    /**
     * Pediatría informa cómo está la licencia del médico al validar la sesión, en el mismo perfil que
     * confirma que el token sirve. La fecha vive en su base, así que no hay otra forma de saberla, y
     * la vencida no llega nunca hasta acá: ese pedido lo rechaza el middleware.
     */
    override suspend fun avisoDeLicencia(): AvisoLicencia? {
        val licencia = leerPerfilDeLicencia() as? EstadoLicenciaRemoto.Vigente ?: return null
        if (!licencia.porVencer) return null
        return AvisoLicencia(especialidad, licencia.vence)
    }

    /** Lo que dice el servidor ahora mismo, no la copia del dispositivo. Un solo pedido, sin reintento. */
    override suspend fun licenciaDelServidor(): EstadoLicenciaRemoto = leerPerfilDeLicencia()

    /**
     * Pregunta por `auth/perfil` y traduce la respuesta: con licencia es [EstadoLicenciaRemoto.Vigente]; el `403
     * licencia_vencida` es [EstadoLicenciaRemoto.Vencida], salvo que su cuerpo traiga `licencia` **explícitamente nula**
     * (el médico no tiene ninguna fila): entonces es [EstadoLicenciaRemoto.SinLicencia]. Sin la clave, con otro tipo o sin
     * cuerpo es `Vencida` (ante la duda se bloquea, RF-21). Todo lo demás (sin red, 5xx, 429, `tobb_caido`, otro 401 o
     * 403, un 200 sin licencia) es [EstadoLicenciaRemoto.SinDato]: el servidor no opinó y decide la copia local.
     *
     * Solo lee. Loguea el código del error y nunca el token, las fechas ni el cuerpo. La cancelación se relanza, no es un error.
     */
    private suspend fun leerPerfilDeLicencia(): EstadoLicenciaRemoto {
        val respuesta = try {
            api.get("auth/perfil")
        } catch (e: CancellationException) {
            throw e
        } catch (e: TobbException) {
            log.w { "no se pudo preguntar por la licencia: ${e.codigo ?: e.status}" }
            if (e.status != 403 || e.codigo != CODIGO_LICENCIA_VENCIDA) return EstadoLicenciaRemoto.SinDato
            // Solo el `licencia: null` explícito dice que no hay fila; sin la clave, con otro tipo o sin cuerpo se bloquea (RF-21).
            return if (e.cuerpo?.get("licencia") is JsonNull) EstadoLicenciaRemoto.SinLicencia else EstadoLicenciaRemoto.Vencida
        } catch (e: Throwable) {
            log.w { "no se pudo preguntar por la licencia: ${e::class.simpleName}" }
            return EstadoLicenciaRemoto.SinDato
        }
        val licencia = api.leerOpcional(HcPerfilRemoto.serializer(), respuesta, "perfil")?.licencia
        if (licencia == null || licencia.vence.isBlank()) return EstadoLicenciaRemoto.SinDato
        return EstadoLicenciaRemoto.Vigente(licencia.vence, licencia.avisoDesde, licencia.porVencer)
    }

    /**
     * Las licencias viven en la base de pediatría, no en turnos: es esa historia clínica la que se
     * cobra y la que deja entrar o no. La API las devuelve con el número de médico de turnos, que es
     * el que tiene la app; los médicos todavía no vinculados no vienen, porque no hay cómo nombrarlos.
     *
     * Solo las ve el administrador. Si el que pregunta es un médico, la API responde 403 y acá queda
     * la lista vacía: no es un error que haya que mostrarle a nadie.
     */
    override suspend fun traerLicencias(): List<Licencia> {
        val r = try {
            api.get("licencias")
        } catch (e: TobbException) {
            if (e.codigo == "sin_permiso") return emptyList()
            throw e
        }
        val remotas = api.leerOpcional(ListSerializer(HcLicenciaRemota.serializer()), r, "licencias").orEmpty()
        return remotas.map {
            Licencia(
                medicoId = TobbIds.medico(it.medicoIdTobb),
                fechaExpiracion = it.vence,
                fechaAviso = it.avisoDesde,
                importe = it.importe,
                activo = it.activo == 1,
            )
        }
    }

    /**
     * Guarda la licencia en pediatría. Se identifica por el número de médico de turnos; si ese médico
     * no está vinculado del otro lado no hay nada que guardar (la API responde 404) y devuelve false.
     */
    override suspend fun guardarLicencia(licencia: Licencia): Boolean {
        val numero = TobbIds.numero(licencia.medicoId) ?: return false
        val cuerpo = HcLicenciaRequest(
            vence = licencia.fechaExpiracion,
            avisoDesde = licencia.fechaAviso,
            importe = licencia.importe,
            activo = if (licencia.activo) 1 else 0,
        )
        return try {
            api.put("licencias/$numero", api.cuerpo(HcLicenciaRequest.serializer(), cuerpo))
            true
        } catch (e: TobbException) {
            log.w(e) { "pediatría no guardó la licencia de ${licencia.medicoId}" }
            false
        }
    }

    /**
     * A qué galería de pediatría va este adjunto, o null si esa sección no tiene dónde guardarlo.
     *
     * Los que cuelgan de una lista van por el tipo de la fila; los demás, por la sección. Todo lo que
     * no tiene tabla propia (evolución, documentos, la historia clínica digitalizada) cae en las fotos
     * de la consulta, que es donde la web las muestra.
     */
    private suspend fun tipoDeArchivo(archivo: Archivo): String? {
        archivo.registroId?.let { id ->
            val tipo = hq.registroPorId(id).uno { it.tipo } ?: return null
            return if (tipo in TIPOS_DE_REGISTRO) tipo else null
        }
        return when (archivo.seccion) {
            "neonatales" -> "neonatales"
            "familigrama" -> "familigrama"
            else -> "consulta"
        }
    }

    companion object {
        private val SERIALIZER_CAMPOS = MapSerializer(String.serializer(), String.serializer())
        private val SERIALIZER_SECCIONES = MapSerializer(String.serializer(), SERIALIZER_CAMPOS)
        private val SERIALIZER_IDS = ListSerializer(String.serializer())
        private val SERIALIZER_TOPES = MapSerializer(String.serializer(), Int.serializer())
        private val jsonDeTopes = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

        /** Spec 011: en los campos de una internación, el id local de la ficha de su ítem y el id del ítem en la web. */
        const val CAMPO_ITEM = "_item"
        const val CAMPO_ITEM_REMOTO = "_item_remoto"

        /** La de [PacientesHcRepository]: es la misma clave. */
        const val EXTRA_HC_PACIENTE_ID = PacientesHcRepository.EXTRA_HC_PACIENTE_ID

        /** Spec 012: la sección del desarrollo madurativo y el bloque del paciente en `GET consultas/{id}`. */
        const val SECCION_DESARROLLO = "desarrollo"
        private const val CLAVE_DESARROLLO_PACIENTE = "desarrollo_paciente"

        /** La de [PacientesHcRepository]; el que más tiene ronda los novecientos. */
        const val PAGINA_PACIENTES = PacientesHcRepository.PAGINA_PACIENTES

        /** Código con el que el servidor rechaza al médico cuya licencia está vencida o dada de baja. */
        private const val CODIGO_LICENCIA_VENCIDA = "licencia_vencida"

        /** El endpoint nuevo responde así cuando falta la marca de versión: servidor viejo (spec 011, §1.4). */
        private const val CODIGO_NO_DISPONIBLES = "antecedentes_no_disponibles"

        /** Listas cuyas filas aceptan adjuntos: la foto cuelga de la fila, no de la consulta. */
        val TIPOS_DE_REGISTRO = setOf("examen_complementario", "internacion")

        /** Secciones que en realidad son antecedentes del paciente: id de sección => categoría. */
        val CATEGORIAS = mapOf(
            SeccionesComunes.ANTECEDENTES_PERSONALES to "personales",
            SeccionesComunes.ANTECEDENTES_FAMILIARES to "familiares",
        )

        /** Campos del examen físico que pediatría conoce. Los demás no viajan: no los muestra. */
        val CAMPOS_EXAMEN = listOf(
            "peso", "peso_percentil", "talla", "talla_percentil", "imc", "imc_percentil",
            "perimetro_cefalico", "perimetro_cefalico_percentil", "tension_arterial", "ipd", "nota",
        )

        /** Examen físico local en el formato que espera la API. */
        fun aCampos(e: ExamenFisico): Map<String, String> = mapOf(
            "peso" to e.peso,
            "peso_percentil" to e.pesoPercentil,
            "talla" to e.talla,
            "talla_percentil" to e.tallaPercentil,
            "imc" to e.imc,
            "imc_percentil" to e.imcPercentil,
            "perimetro_cefalico" to e.perimetroCefalico,
            "perimetro_cefalico_percentil" to e.perimetroCefalicoPercentil,
            "tension_arterial" to e.tensionArterial,
            "ipd" to e.ipd,
            "nota" to e.nota,
        )
    }
}
