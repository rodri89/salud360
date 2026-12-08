package com.salud360.core.data.repos

import com.salud360.core.data.odontologia.motivoDeLaCartera
import co.touchlab.kermit.Logger
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.hcgeneral.MotivoHc
import com.salud360.core.data.hcgeneral.ResultadoVinculo
import com.salud360.core.data.hcgeneral.documentoParaHc
import com.salud360.core.data.hcgeneral.historiasConCartera
import com.salud360.core.data.hcgeneral.idLocalDeFicha
import com.salud360.core.data.hcgeneral.mensajeDocumentoInvalido
import com.salud360.core.data.hcgeneral.pedidoResolver
import com.salud360.core.data.hcgeneral.resultadoDe
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.network.hc.PacientesHcApi
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.odontologia.EmparejamientoCartera
import com.salud360.core.data.odontologia.MotivoSinVinculo
import com.salud360.core.data.odontologia.TextosVinculoOdontologia
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.completarConFicha
import com.salud360.core.data.odontologia.decidirVinculoPorDni
import com.salud360.core.data.odontologia.dnisRepetidos
import com.salud360.core.data.odontologia.emparejarFicha
import com.salud360.core.data.odontologia.indicePorDni
import com.salud360.core.data.odontologia.vinculoSigueValiendo
import com.salud360.core.data.uno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.pacientes.Sexo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate

/**
 * Cómo se arma la cartera de una HC y cómo se vincula un paciente con su ficha. [DE_SIEMPRE]: pediatría y la HC general
 * (spec 002: id de turnos o propio, nunca por documento; el vínculo lo resuelve `pacientes/resolver`). [POR_DNI]: odontología
 * (spec 102: la web no guarda el paciente de turnos, así que se empareja y se vincula solo por DNI, RF-22 a RF-29c).
 */
enum class EstrategiaCartera { DE_SIEMPRE, POR_DNI }

/** Cuántos pacientes llegaron de las carteras y por qué no llegaron las que fallaron (una por HC). */
data class ResultadoCarteras(val traidos: Int, val motivos: List<MotivoHc>)

/**
 * Pacientes de cada historia clínica con API (spec 002, parte 1): la cartera del médico y el vínculo de cada
 * paciente con su ficha. Atiende pediatría y la HC general por igual; lo que cambia es la [PacientesHcApis].
 *
 * El dueño de las fichas es la web de cada HC: lo que llega se guarda con `dirty = false` (también el vínculo, que
 * vive en `paciente_extra` con la especialidad y la clave [EXTRA_HC_PACIENTE_ID]).
 *
 * @param nombresHc código de HC → nombre visible, para nombrarla en los motivos (D3).
 * @param esperar la pausa antes de reintentar un `503 ocupado`; los tests la pasan sin dormir.
 * @param estrategias la [EstrategiaCartera] de cada HC; las que no figuran, [EstrategiaCartera.DE_SIEMPRE].
 */
class PacientesHcRepository(
    private val db: Salud360Db,
    private val apis: PacientesHcApis,
    private val nombresHc: Map<String, String>,
    private val esperar: suspend (Long) -> Unit = { delay(it) },
    private val estrategias: Map<String, EstrategiaCartera> = emptyMap(),
) {
    private val log = Logger.withTag("PacientesHc")
    private val pq get() = db.pacientesQueries

    /**
     * Trae la cartera del médico en [especialidad], de a páginas, y la deja vinculada en el dispositivo. Devuelve
     * cuántos llegaron; si falla lanza [TobbException] (lo de las páginas anteriores queda guardado).
     *
     * El paciente que ya está no se pisa (RF-13): acá llega la ficha de la HC, y la de turnos suele tener más cosas
     * (la obra social con su plan, el teléfono actualizado). Lo que sí se asegura siempre es el vínculo con el
     * médico, que es lo que hace que aparezca en su lista, y el id de su ficha, así abrir la historia clínica no
     * tiene que volver a resolverlo por documento.
     */
    suspend fun traerCartera(medicoId: Id, especialidad: String): Int {
        val api = apis.porEspecialidad[especialidad] ?: return 0
        if (porDni(especialidad)) return traerCarteraPorDni(api, medicoId, especialidad)
        var desde = 0
        var total = 0
        while (true) {
            val pagina = api.pagina(desde, PAGINA_PACIENTES)
            if (pagina.fichas.isEmpty()) break
            val ahora = ahoraMillis()
            // En una transacción por página: de a una fila, quinientos pacientes tardan casi un minuto, y esto
            // corre al abrir la pantalla.
            db.transaction {
                for (ficha in pagina.fichas) guardarPacienteDeCartera(ficha, especialidad, medicoId, ahora)
            }
            total += pagina.fichas.size
            if (!pagina.hayMas) break
            desde += pagina.fichas.size
        }
        log.i { "llegaron $total pacientes de la cartera de $medicoId en $especialidad" }
        return total
    }

    /**
     * Trae la cartera de cada historia clínica habilitada del médico que tiene API (RF-8), una por una. La que falla
     * queda como [MotivoHc] y no frena a las demás (RF-9); la lista muestra lo que ya había.
     */
    suspend fun sincronizarCarteras(medicoId: Id): ResultadoCarteras {
        val habilitadas = db.authQueries.medicoPorId(medicoId).uno { it.toModel() }?.especialidadesHc.orEmpty()
        var traidos = 0
        val motivos = mutableListOf<MotivoHc>()
        for (especialidad in historiasConCartera(habilitadas, apis.porEspecialidad.keys)) {
            try {
                traidos += traerCartera(medicoId, especialidad)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                log.w(e) { "no llegó la cartera de $medicoId en $especialidad" }
                val error = e as? TobbException
                    ?: TobbException(0, "respuesta", "No se pudo leer la cartera: ${e.message ?: "error"}")
                motivos += motivoDeLaCartera(especialidad, nombresHc[especialidad] ?: especialidad, error)
            }
        }
        return ResultadoCarteras(traidos, motivos)
    }

    /** Id de la ficha del paciente en esa historia clínica, si ya se conoce (RF-35). */
    suspend fun fichaConocida(pacienteId: Id, especialidad: String): Long? =
        pq.extrasDePaciente(pacienteId, especialidad).lista { it.toModel() }
            .firstOrNull { it.clave == EXTRA_HC_PACIENTE_ID }?.valor?.toLongOrNull()

    /**
     * La ficha del paciente en [especialidad] (RF-10). Si ya se conoce la devuelve sin red (RF-35); si no, la pide a
     * la web, que la busca por paciente de turnos o por documento y la crea si no hay ninguna. Con un documento que
     * no sirve no se pide nada (RF-12). Lo llama quien la necesita: abrir una sección que lee de la web o enviar la
     * primera consulta.
     */
    suspend fun vinculo(
        pacienteId: Id,
        especialidad: String,
        alResolver: (suspend (HcPacienteFicha) -> Unit)? = null,
    ): ResultadoVinculo {
        fichaConocida(pacienteId, especialidad)?.let { return ResultadoVinculo.Vinculado(it) }
        if (porDni(especialidad)) return comoResultadoVinculo(vinculoPorDni(pacienteId, especialidad))
        return resolver(pacienteId, especialidad, elegida = null, alResolver = alResolver)
    }

    /**
     * Le pregunta a la historia clínica por el paciente solo para leer el **sexo** que informa (`null` si no lo
     * informa, si el documento no sirve o si falla). No guarda ni pisa el vínculo: el que ya está guardado manda
     * (RF-35), aunque la respuesta traiga otro id.
     */
    suspend fun sexoDelServidor(pacienteId: Id, especialidad: String): String? {
        val api = apis.porEspecialidad[especialidad] ?: return null
        val paciente = pq.pacientePorId(pacienteId).uno { it.toModel() } ?: return null
        if (documentoParaHc(paciente.dni) == null) return null
        val pedido = pedidoResolver(paciente, TobbIds.numero(pacienteId) ?: idTobbDeExtras(pacienteId))
        return try {
            api.resolver(pedido, null).paciente.sexo
        } catch (e: TobbException) {
            log.i { "no se pudo leer el sexo de $pacienteId en $especialidad: ${e.codigo}" }
            null
        }
    }

    /** Vincula con la ficha que eligió el médico entre las candidatas de [ResultadoVinculo.ElegirFicha] (RF-11). */
    suspend fun elegirFicha(pacienteId: Id, especialidad: String, fichaId: Long): ResultadoVinculo =
        resolver(pacienteId, especialidad, elegida = fichaId)

    /**
     * `pacientes/resolver` y, si queda vinculado, el vínculo guardado sin `dirty` (el dueño es la web). Lo que no
     * vincula no guarda nada. Solo se traducen los errores de la API ([TobbException]); otro error sigue de largo,
     * como antes en pediatría.
     */
    private suspend fun resolver(
        pacienteId: Id,
        especialidad: String,
        elegida: Long?,
        alResolver: (suspend (HcPacienteFicha) -> Unit)? = null,
    ): ResultadoVinculo {
        val api = apis.porEspecialidad[especialidad]
            ?: return ResultadoVinculo.NoSePudo(TobbException(0, "sin_api", "La historia clínica de $especialidad no tiene API"))
        val paciente = pq.pacientePorId(pacienteId).uno { it.toModel() }
            ?: return ResultadoVinculo.NoSePudo(TobbException(0, PACIENTE_NO_ESTA, "El paciente no está en el dispositivo"))
        if (documentoParaHc(paciente.dni) == null) {
            return ResultadoVinculo.DocumentoInvalido(mensajeDocumentoInvalido(paciente.dni))
        }
        val pedido = pedidoResolver(paciente, TobbIds.numero(pacienteId) ?: idTobbDeExtras(pacienteId))
        val respuesta = try {
            try {
                api.resolver(pedido, elegida)
            } catch (e: TobbException) {
                // Otro pedido con el mismo documento está creando la ficha (D4): una vez más, cuando ya terminó.
                if (e.codigo != "ocupado") throw e
                log.i { "la web está ocupada con el documento de $pacienteId en $especialidad: se reintenta" }
                esperar(ESPERA_OCUPADO)
                api.resolver(pedido, elegida)
            }
        } catch (e: TobbException) {
            log.w(e) { "no quedó vinculado $pacienteId en $especialidad" }
            return resultadoDe(e)
        }
        val fichaId = respuesta.paciente.id
        // Lo que informa la respuesta (hoy el sexo de pediatría), antes de guardar el vínculo: si esto falla, el
        // vínculo ya resuelto no se pierde.
        alResolver?.invoke(respuesta.paciente)
        pq.upsertPacienteExtra(
            PacienteExtra(pacienteId, especialidad, EXTRA_HC_PACIENTE_ID, fichaId.toString()).toRow(ahoraMillis(), dirty = false),
        )
        log.i { "$pacienteId vinculado con la ficha $fichaId de $especialidad (${respuesta.vinculadoPor})" }
        return ResultadoVinculo.Vinculado(fichaId)
    }

    private fun porDni(especialidad: String): Boolean = estrategias[especialidad] == EstrategiaCartera.POR_DNI

    // ---------- Estrategia por DNI (odontología, spec 102) ----------

    /**
     * RF-21 a RF-25: el vínculo guardado, o la búsqueda en la cartera por el DNI del paciente (`pacientes?dni=`). Una sola
     * ficha lo vincula (en `paciente_extra`, sin `dirty`: nunca se manda a la web ni a turnos); ninguna, varias o un DNI que
     * no sirve, no (y con el DNI inválido no se pide nada). Si el vínculo se había descartado (RF-29c) y la búsqueda no
     * encuentra la ficha, el motivo es «ya no está vinculado».
     */
    suspend fun vinculoPorDni(pacienteId: Id, especialidad: String): VinculoPorDni {
        fichaConocida(pacienteId, especialidad)?.let { return VinculoPorDni.Vinculado(it) }
        val api = apis.porEspecialidad[especialidad]
            ?: return VinculoPorDni.NoSePudo(TobbException(0, "sin_api", "La historia clínica de $especialidad no tiene API"))
        val paciente = pq.pacientePorId(pacienteId).uno { it.toModel() }
            ?: return VinculoPorDni.NoSePudo(TobbException(0, PACIENTE_NO_ESTA, "El paciente no está en el dispositivo"))
        val dni = documentoParaHc(paciente.dni) ?: return decidirVinculoPorDni(paciente.dni, emptyList())
        val fichas = try {
            api.buscarPorDni(dni)
        } catch (e: TobbException) {
            log.w(e) { "no se pudo buscar por DNI a $pacienteId en $especialidad" }
            return VinculoPorDni.NoSePudo(e)
        }
        val decision = decidirVinculoPorDni(paciente.dni, fichas)
        if (decision is VinculoPorDni.Vinculado) {
            guardarVinculo(pacienteId, especialidad, decision.fichaId, ahoraMillis())
            log.i { "$pacienteId vinculado por DNI con la ficha ${decision.fichaId} de $especialidad" }
            return decision
        }
        val descartado = extra(pacienteId, especialidad, EXTRA_VINCULO_DESCARTADO) != null
        if (descartado && decision is VinculoPorDni.SinVincular && decision.motivo == MotivoSinVinculo.SIN_FICHA) {
            return VinculoPorDni.SinVincular(MotivoSinVinculo.YA_NO_VINCULADO, TextosVinculoOdontologia.YA_NO_VINCULADO)
        }
        return decision
    }

    /** [vinculoPorDni] con la forma de siempre, para quien llama a [vinculo] sin saber la estrategia. */
    private fun comoResultadoVinculo(v: VinculoPorDni): ResultadoVinculo = when (v) {
        is VinculoPorDni.Vinculado -> ResultadoVinculo.Vinculado(v.fichaId)
        is VinculoPorDni.NoSePudo -> ResultadoVinculo.NoSePudo(v.error)
        is VinculoPorDni.SinVincular -> when (v.motivo) {
            MotivoSinVinculo.DOCUMENTO_INVALIDO -> ResultadoVinculo.DocumentoInvalido(v.mensaje)
            MotivoSinVinculo.SIN_FICHA -> ResultadoVinculo.NoSePudo(TobbException(0, "sin_ficha", v.mensaje))
            MotivoSinVinculo.VARIAS_FICHAS -> ResultadoVinculo.NoSePudo(TobbException(0, "varias_fichas", v.mensaje))
            MotivoSinVinculo.YA_NO_VINCULADO -> ResultadoVinculo.NoSePudo(TobbException(0, "ya_no_vinculado", v.mensaje))
        }
    }

    /**
     * RF-27 a RF-29c: la cartera de a páginas, emparejada por DNI con los pacientes de la app. Todo con `dirty = 0`
     * (RF-29b). Se guarda recién con la cartera **completa** (todas las páginas sin error): con la spec 009 hace falta saber
     * qué DNI tienen varias fichas ([dnisRepetidos]), que van cada una con su registro propio para que el unificador decida
     * si son fichas gemelas o personas distintas (102 RF-25 y RF-27 modificadas). Después se revisan los vínculos de los
     * pacientes del médico y se descartan los que ya no valen.
     */
    private suspend fun traerCarteraPorDni(api: PacientesHcApi, medicoId: Id, especialidad: String): Int {
        val fichas = mutableListOf<HcPacienteFicha>()
        var desde = 0
        while (true) {
            val pagina = api.pagina(desde, PAGINA_PACIENTES)
            if (pagina.fichas.isEmpty()) break
            fichas += pagina.fichas
            if (!pagina.hayMas) break
            desde += pagina.fichas.size
        }
        val cartera = fichas.associateBy { it.id }
        val repetidos = dnisRepetidos(fichas)
        val indice = indiceParaEmparejar(especialidad)
        val vinculadas = fichasVinculadas(especialidad)
        // En una transacción por tanda, como antes por página: de a una fila tarda demasiado.
        for (tanda in fichas.chunked(PAGINA_PACIENTES)) {
            val ahora = ahoraMillis()
            db.transaction {
                for (ficha in tanda) {
                    guardarPorDni(ficha, emparejarConLaUnion(ficha, indice, especialidad, repetidos, vinculadas), especialidad, medicoId, ahora)
                }
            }
        }
        descartarVinculosQueNoValen(medicoId, especialidad, cartera)
        log.i { "llegaron ${cartera.size} pacientes de la cartera de $medicoId en $especialidad (por DNI)" }
        return cartera.size
    }

    private suspend fun guardarPorDni(
        ficha: HcPacienteFicha,
        emparejamiento: EmparejamientoCartera,
        especialidad: String,
        medicoId: Id,
        ahora: Long,
    ) {
        val id = emparejamiento.pacienteId
        val fila = pq.pacientePorId(id).uno { it }
        val existente = fila?.toModel()
        val nuevo = when {
            existente == null -> completarConFicha(Paciente(id = id, dni = ficha.dni.trim(), nombre = "", apellido = ""), ficha)
            // Uno con cambios sin enviar no se completa: se mandaría a turnos junto con ellos (RF-29b).
            fila.dirty != 0L -> existente
            else -> completarConFicha(existente, ficha)
        }
        if (nuevo != existente) pq.upsertPaciente(nuevo.toRow(ahora, dirty = false))
        if (pq.vinculo(medicoId, id).uno { it } == null) {
            pq.upsertMedicoPaciente(MedicoPaciente(medicoId, id).toRow(ahora, dirty = false))
        }
        // Solo si el DNI coincide (un propio cuya ficha cambió de DNI no se vuelve a vincular solo) y sin pisar otro vínculo.
        val conocida = fichaConocida(id, especialidad)
        if ((conocida == null || conocida == ficha.id) && vinculoSigueValiendo(ficha.id, nuevo.dni, mapOf(ficha.id to ficha))) {
            guardarVinculo(id, especialidad, ficha.id, ahora)
        }
    }

    /**
     * Spec 103 (RF-32): el paciente de la app para una ficha de la cartera por DNI, sin pedir nada a la web: el que ya está
     * vinculado con esa ficha; si no, el de las reglas de la cartera ([emparejarConLaUnion], RF-27, RF-29, RF-29b), que lo
     * agrega o lo vincula, con `dirty = 0`.
     */
    suspend fun pacienteDeFichaPorDni(ficha: HcPacienteFicha, especialidad: String, medicoId: Id): Id {
        val ahora = ahoraMillis()
        val vinculado = fichasVinculadas(especialidad)[ficha.id]
        if (vinculado != null) {
            if (pq.vinculo(medicoId, vinculado).uno { it } == null) {
                pq.upsertMedicoPaciente(MedicoPaciente(medicoId, vinculado).toRow(ahora, dirty = false))
            }
            return vinculado
        }
        val emparejado = emparejarConLaUnion(ficha, indiceParaEmparejar(especialidad), especialidad, emptySet(), emptyMap())
        db.transaction { guardarPorDni(ficha, emparejado, especialidad, medicoId, ahora) }
        return emparejado.pacienteId
    }

    /**
     * Con qué registro va una ficha de la cartera por DNI (RF-27 con la spec 009):
     * 1. el que ya está vinculado con esa ficha ([vinculadas]);
     * 2. si no, el paciente de la app de [emparejarFicha] (sin satélites, y nadie si el DNI tiene varias fichas en la cartera),
     *    salvo que ya tenga **otra** ficha de esta HC: nunca se mezclan dos fichas en un registro;
     * 3. si no, su registro propio o, si ese ya se unió con otro, el que quedó (009 RF-12: no se vuelve a crear).
     */
    private suspend fun emparejarConLaUnion(
        ficha: HcPacienteFicha,
        indice: Map<String, List<Id>>,
        especialidad: String,
        repetidos: Set<String>,
        vinculadas: Map<Long, Id>,
    ): EmparejamientoCartera {
        vinculadas[ficha.id]?.let { return EmparejamientoCartera.DeLaApp(it) }
        val emparejado = emparejarFicha(ficha, indice, especialidad, repetidos)
        if (emparejado is EmparejamientoCartera.DeLaApp) {
            val otra = fichaConocida(emparejado.pacienteId, especialidad)
            if (otra == null || otra == ficha.id) return emparejado
        }
        return EmparejamientoCartera.Propio(destinoDeUnion(pq, idLocalDeFicha(especialidad, ficha)))
    }

    /** Los pacientes de la app por DNI para emparejar, sin los satélites (spec 009). */
    private suspend fun indiceParaEmparejar(especialidad: String): Map<String, List<Id>> =
        indicePorDni(pq.pacientes().lista { it.id to it.dni }, especialidad, pq.satelites().lista { it.paciente_id }.toSet())

    /** Ficha de [especialidad] → registro del dispositivo (no borrado) vinculado con ella; con varios, el de id menor. */
    private suspend fun fichasVinculadas(especialidad: String): Map<Long, Id> {
        val vivos = pq.pacientes().lista { it.id }.toSet()
        return pq.extrasConPrefijo(especialidad, EXTRA_HC_PACIENTE_ID).lista { it.toModel() }
            .filter { it.clave == EXTRA_HC_PACIENTE_ID && it.pacienteId in vivos }
            .mapNotNull { e -> e.valor.toLongOrNull()?.let { it to e.pacienteId } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, ids) -> ids.min() }
    }

    /** RF-29c: con la cartera completa, descarta los vínculos de los pacientes del médico cuya ficha no vino o vino con otro DNI. */
    private suspend fun descartarVinculosQueNoValen(medicoId: Id, especialidad: String, cartera: Map<Long, HcPacienteFicha>) {
        val ahora = ahoraMillis()
        val pacientes = pq.pacientesDeMedico(medicoId).lista { it.toModel() }
        db.transaction {
            for (p in pacientes) {
                val fichaId = fichaConocida(p.id, especialidad) ?: continue
                if (vinculoSigueValiendo(fichaId, p.dni, cartera)) continue
                pq.upsertPacienteExtra(
                    PacienteExtra(p.id, especialidad, EXTRA_HC_PACIENTE_ID, fichaId.toString()).toRow(ahora, deleted = true, dirty = false),
                )
                pq.upsertPacienteExtra(
                    PacienteExtra(p.id, especialidad, EXTRA_VINCULO_DESCARTADO, fichaId.toString()).toRow(ahora, dirty = false),
                )
                log.i { "se descartó el vínculo de ${p.id} con la ficha $fichaId de $especialidad" }
            }
        }
    }

    /** El vínculo, sin `dirty`; si se había descartado uno, la marca se borra. */
    private suspend fun guardarVinculo(pacienteId: Id, especialidad: String, fichaId: Long, ahora: Long) {
        pq.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, EXTRA_HC_PACIENTE_ID, fichaId.toString()).toRow(ahora, dirty = false))
        extra(pacienteId, especialidad, EXTRA_VINCULO_DESCARTADO)?.let {
            pq.upsertPacienteExtra(it.toRow(ahora, deleted = true, dirty = false))
        }
    }

    private suspend fun extra(pacienteId: Id, especialidad: String, clave: String): PacienteExtra? =
        pq.extrasDePaciente(pacienteId, especialidad).lista { it.toModel() }.firstOrNull { it.clave == clave }

    private suspend fun idTobbDeExtras(pacienteId: Id): Long? =
        pq.extrasDePaciente(pacienteId, "turnos").lista { it.toModel() }
            .firstOrNull { it.clave == "tobb_id" }?.valor?.toLongOrNull()

    private suspend fun guardarPacienteDeCartera(ficha: HcPacienteFicha, especialidad: String, medicoId: Id, ahora: Long) {
        // Si ese registro ya se unió con otro (spec 009), la ficha va al que quedó: no se vuelve a crear (RF-12).
        val id = destinoDeUnion(pq, idLocalDeFicha(especialidad, ficha))
        if (pq.pacientePorId(id).uno { it } == null) {
            pq.upsertPaciente(
                Paciente(
                    id = id,
                    dni = ficha.dni.trim(),
                    nombre = ficha.nombre.trim(),
                    apellido = ficha.apellido.trim(),
                    sexo = ficha.sexo?.trim()?.uppercase()?.let { s -> runCatching { Sexo.valueOf(s) }.getOrNull() },
                    fechaNacimiento = ficha.fechaNacimiento?.let { f -> runCatching { LocalDate.parse(f) }.getOrNull() },
                    telefono = ficha.telefono, mail = ficha.mail,
                    domicilio = ficha.domicilio, localidad = ficha.localidad,
                    obraSocial = ficha.obraSocial, numeroAfiliado = ficha.numeroAfiliado,
                    obraSocialPlan = ficha.obraSocialPlan,
                    nombrePadre = ficha.nombrePadre, nombreMadre = ficha.nombreMadre,
                    cantidadHermanos = ficha.cantidadHermanos.takeIf { h -> h > 0 },
                    nombreFamiliar = ficha.nombreFamiliar, telefonoFamiliar = ficha.telefonoFamiliar,
                ).toRow(ahora, dirty = false),
            )
        }
        if (pq.vinculo(medicoId, id).uno { it } == null) {
            pq.upsertMedicoPaciente(MedicoPaciente(medicoId, id).toRow(ahora, dirty = false))
        }
        // El vínculo guardado no se revalida; se reescribe solo si falta o es el mismo, así el que quedó `dirty`
        // de antes (pediatría lo guardaba así) se limpia.
        val conocida = fichaConocida(id, especialidad)
        if (conocida == null || conocida == ficha.id) {
            pq.upsertPacienteExtra(
                PacienteExtra(id, especialidad, EXTRA_HC_PACIENTE_ID, ficha.id.toString()).toRow(ahora, dirty = false),
            )
        }
    }

    companion object {
        /** Clave de `paciente_extra` donde se guarda el id del paciente en la historia clínica. */
        const val EXTRA_HC_PACIENTE_ID = "hc_paciente_id"

        /** Clave de `paciente_extra` con la ficha cuyo vínculo se descartó por la cartera (RF-29c, estrategia por DNI). */
        const val EXTRA_VINCULO_DESCARTADO = "hc_vinculo_descartado"

        /** Cuántos pacientes por pedido al traer la cartera (las APIs aceptan hasta 1000). */
        const val PAGINA_PACIENTES = 300

        /** Código del [ResultadoVinculo.NoSePudo] cuando el paciente no está en el dispositivo (no se pidió nada). */
        const val PACIENTE_NO_ESTA = "paciente_no_esta"

        /** Cuánto se espera antes de reintentar un `503 ocupado` (D4). */
        const val ESPERA_OCUPADO = 2_000L
    }
}
