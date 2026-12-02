package com.salud360.core.data.network.hc

import com.salud360.core.data.odontologia.MontoAEnviar
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * La escritura de la HC de odontología (spec 104, RF-10, RF-20 a RF-27), contra los pedidos de la sección «Escritura del
 * médico» de `md/API_SALUD360_ODONTOLOGIA.md`. Los ids son los de la web. Cada pedido lleva su clave de envío en
 * `X-Salud360-Clave` (la web lo aplica una sola vez, RF-33) y es **uno**: si falla lanza [TobbException] con su estado, su
 * código y el cuerpo (`409 conflicto` con la `version` de la web, `413 archivo_muy_grande`, `422 validacion` con el texto de
 * la web, `403 seccion_no_habilitada`, `licencia_vencida`, `no_corresponde`, `404 no_encontrado`, o `red` sin conexión), que
 * clasifica `clasificarErrorOdontologia`. No reintenta: eso es del motor de envío. Es una interfaz para probar sin red.
 */
interface OdontologiaEscrituraApi {
    /**
     * `POST pacientes` (spec 104, RF-70 a RF-76): crea la ficha del paciente nuevo y la asigna al médico, o asigna la que ya
     * hay con ese DNI (completando solo sus vacíos), o devuelve la que ya está en la cartera. [datos]: los de `fichaParaEnviar`.
     */
    suspend fun crearFicha(clave: String, datos: Map<String, String>): HcPacienteFicha

    /** `POST consultas`: consulta de odontología general nueva del médico para el paciente (RF-10). */
    suspend fun crearConsulta(clave: String, pacienteWebId: Long): ConsultaOdontologiaWebDto

    /** `PUT pacientes/{id}/alerta` (RF-20, RF-40): [alerta] `si`/`no`; [version] la leída (null si no había); [forzar] «Enviar igual». */
    suspend fun guardarAlerta(
        clave: String,
        pacienteWebId: Long,
        alerta: String,
        descripcion: String,
        consultaWebId: Long,
        version: String?,
        forzar: Boolean,
    ): AlertaWebDto

    /** `PUT pacientes/{id}/odontograma` (RF-21, RF-40): el odontograma completo en el formato de la web. */
    suspend fun guardarOdontograma(
        clave: String,
        pacienteWebId: Long,
        cuadrados: JsonObject,
        circulos: JsonObject,
        tiempoEstimado: String,
        planTratamiento: String,
        consultaWebId: Long,
        version: String?,
        forzar: Boolean,
    ): OdontogramaWebDto

    /** `POST pacientes/{id}/plan` (RF-22): con la fecha de la app, sin completar. */
    suspend fun agregarPlan(clave: String, pacienteWebId: Long, trabajoRealizar: String, fecha: LocalDate, consultaWebId: Long): PlanWebDto

    /** `PUT plan/{id}` (RF-22, RF-42): un solo campo. */
    suspend fun cambiarPlan(clave: String, planWebId: Long, cambio: CambioDelPlan): PlanWebDto

    /** `DELETE plan/{id}` (RF-27): devuelve el id borrado. */
    suspend fun borrarPlan(clave: String, planWebId: Long): Long

    /** `POST pacientes/{id}/trabajos` (RF-23, RF-24): montos ya con dos decimales; devuelve la fila y los saldos de todas. */
    suspend fun agregarTrabajo(
        clave: String,
        pacienteWebId: Long,
        fecha: LocalDate,
        trabajoRealizado: String,
        debe: String,
        haber: String,
        consultaWebId: Long,
    ): TrabajoEscritoDto

    /** `PUT trabajos/{id}` (RF-24b, RF-25): los cuatro campos juntos; un monto sin tocar viaja exacto. */
    suspend fun cambiarTrabajo(
        clave: String,
        trabajoWebId: Long,
        fecha: LocalDate,
        trabajoRealizado: String,
        debe: MontoAEnviar,
        haber: MontoAEnviar,
        consultaWebId: Long,
    ): TrabajoEscritoDto

    /** `DELETE trabajos/{id}` (RF-27): el id borrado y los saldos que quedan. */
    suspend fun borrarTrabajo(clave: String, trabajoWebId: Long): BajaConSaldosDto

    /** `POST pacientes/{id}/radiografias` (RF-26): multipart con el archivo en el campo `imagen`, como la web. */
    suspend fun subirRadiografia(
        clave: String,
        pacienteWebId: Long,
        nombre: String,
        bytes: ByteArray,
        titulo: String,
        descripcion: String,
        consultaWebId: Long,
    ): RadiografiaWebDto

    /** `DELETE radiografias/{id}` (RF-27): borra la fila y el archivo; devuelve el id borrado. */
    suspend fun borrarRadiografia(clave: String, radiografiaWebId: Long): Long
}

/** Un cambio del plan: siempre un solo campo (RF-42). */
sealed interface CambioDelPlan {
    data class Fecha(val fecha: LocalDate) : CambioDelPlan
    data class Completado(val completado: Boolean) : CambioDelPlan
    data class Texto(val trabajoRealizar: String) : CambioDelPlan
}

/** El saldo de una fila del trabajo realizado como lo dejó la web (texto con dos decimales). */
@Serializable
data class SaldoWebDto(val id: Long, val saldo: String)

/** Respuesta del alta y la edición de un trabajo realizado: la fila y los saldos de todas las del paciente (RF-23). */
@Serializable
data class TrabajoEscritoDto(val trabajo: TrabajoWebDto, val saldos: List<SaldoWebDto> = emptyList())

/** Respuesta de la baja de un trabajo realizado. */
@Serializable
data class BajaConSaldosDto(val eliminado: Long, val saldos: List<SaldoWebDto> = emptyList())

@Serializable
private data class Eliminado(@SerialName("eliminado") val id: Long)

/** El tipo del archivo por su extensión, como lo entrega la web. */
fun tipoDeRadiografia(nombre: String): String = when (nombre.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "zip" -> "application/zip"
    "rar" -> "application/vnd.rar"
    else -> "application/octet-stream"
}

/** [OdontologiaEscrituraApi] contra el Laravel de odontología. */
class OdontologiaEscrituraApiRemota(private val cliente: HcApiClient) : OdontologiaEscrituraApi {
    private fun clave(clave: String) = mapOf(ENCABEZADO_CLAVE to clave)

    override suspend fun crearFicha(clave: String, datos: Map<String, String>): HcPacienteFicha =
        cliente.leer(
            HcPacienteFicha.serializer(),
            cliente.post("pacientes", buildJsonObject { datos.forEach { (k, v) -> put(k, v) } }.toString(), clave(clave)),
            "ficha",
        )

    override suspend fun crearConsulta(clave: String, pacienteWebId: Long): ConsultaOdontologiaWebDto =
        cliente.leer(
            ConsultaOdontologiaWebDto.serializer(),
            cliente.post("consultas", buildJsonObject { put("paciente_id", pacienteWebId) }.toString(), clave(clave)),
            "consulta",
        )

    override suspend fun guardarAlerta(
        clave: String,
        pacienteWebId: Long,
        alerta: String,
        descripcion: String,
        consultaWebId: Long,
        version: String?,
        forzar: Boolean,
    ): AlertaWebDto {
        val cuerpo = buildJsonObject {
            put("alerta", alerta)
            put("alerta_descripcion", descripcion)
            put("consulta_id", consultaWebId)
            put("version", version)
            put("forzar", forzar)
        }
        return cliente.leer(AlertaWebDto.serializer(), cliente.put("$PACIENTES/$pacienteWebId/alerta", cuerpo.toString(), clave(clave)), "alerta")
    }

    override suspend fun guardarOdontograma(
        clave: String,
        pacienteWebId: Long,
        cuadrados: JsonObject,
        circulos: JsonObject,
        tiempoEstimado: String,
        planTratamiento: String,
        consultaWebId: Long,
        version: String?,
        forzar: Boolean,
    ): OdontogramaWebDto {
        val cuerpo = buildJsonObject {
            put("cuadrados", cuadrados)
            put("circulos", circulos)
            put("tiempo_estimado", tiempoEstimado)
            put("plan_tratamiento", planTratamiento)
            put("consulta_id", consultaWebId)
            put("version", version)
            put("forzar", forzar)
        }
        return cliente.leer(
            OdontogramaWebDto.serializer(),
            cliente.put("$PACIENTES/$pacienteWebId/odontograma", cuerpo.toString(), clave(clave)),
            "odontograma",
        )
    }

    override suspend fun agregarPlan(clave: String, pacienteWebId: Long, trabajoRealizar: String, fecha: LocalDate, consultaWebId: Long): PlanWebDto {
        val cuerpo = buildJsonObject {
            put("trabajo_realizar", trabajoRealizar)
            put("fecha", fecha.toString())
            put("consulta_id", consultaWebId)
        }
        return cliente.leer(PlanWebDto.serializer(), cliente.post("$PACIENTES/$pacienteWebId/plan", cuerpo.toString(), clave(clave)), "plan")
    }

    override suspend fun cambiarPlan(clave: String, planWebId: Long, cambio: CambioDelPlan): PlanWebDto {
        val cuerpo = buildJsonObject {
            when (cambio) {
                is CambioDelPlan.Fecha -> put("fecha", cambio.fecha.toString())
                is CambioDelPlan.Completado -> put("completado", cambio.completado)
                is CambioDelPlan.Texto -> put("trabajo_realizar", cambio.trabajoRealizar)
            }
        }
        return cliente.leer(PlanWebDto.serializer(), cliente.put("plan/$planWebId", cuerpo.toString(), clave(clave)), "plan")
    }

    override suspend fun borrarPlan(clave: String, planWebId: Long): Long =
        cliente.leerTodo(Eliminado.serializer(), cliente.delete("plan/$planWebId", encabezados = clave(clave))).id

    override suspend fun agregarTrabajo(
        clave: String,
        pacienteWebId: Long,
        fecha: LocalDate,
        trabajoRealizado: String,
        debe: String,
        haber: String,
        consultaWebId: Long,
    ): TrabajoEscritoDto {
        val cuerpo = buildJsonObject {
            put("fecha", fecha.toString())
            put("trabajo_realizado", trabajoRealizado)
            put("debe", debe)
            put("haber", haber)
            put("consulta_id", consultaWebId)
        }
        return cliente.leerTodo(TrabajoEscritoDto.serializer(), cliente.post("$PACIENTES/$pacienteWebId/trabajos", cuerpo.toString(), clave(clave)))
    }

    override suspend fun cambiarTrabajo(
        clave: String,
        trabajoWebId: Long,
        fecha: LocalDate,
        trabajoRealizado: String,
        debe: MontoAEnviar,
        haber: MontoAEnviar,
        consultaWebId: Long,
    ): TrabajoEscritoDto {
        val cuerpo = buildJsonObject {
            put("fecha", fecha.toString())
            put("trabajo_realizado", trabajoRealizado)
            put("debe", debe.texto)
            put("haber", haber.texto)
            put("debe_sin_tocar", debe.sinTocar)
            put("haber_sin_tocar", haber.sinTocar)
            put("consulta_id", consultaWebId)
        }
        return cliente.leerTodo(TrabajoEscritoDto.serializer(), cliente.put("trabajos/$trabajoWebId", cuerpo.toString(), clave(clave)))
    }

    override suspend fun borrarTrabajo(clave: String, trabajoWebId: Long): BajaConSaldosDto =
        cliente.leerTodo(BajaConSaldosDto.serializer(), cliente.delete("trabajos/$trabajoWebId", encabezados = clave(clave)))

    override suspend fun subirRadiografia(
        clave: String,
        pacienteWebId: Long,
        nombre: String,
        bytes: ByteArray,
        titulo: String,
        descripcion: String,
        consultaWebId: Long,
    ): RadiografiaWebDto {
        val campos = mapOf("titulo" to titulo, "descripcion" to descripcion, "consulta_id" to consultaWebId.toString())
        val r = cliente.subir(
            "$PACIENTES/$pacienteWebId/radiografias", campos, nombre, tipoDeRadiografia(nombre), bytes,
            campoArchivo = CAMPO_ARCHIVO, encabezados = clave(clave),
        )
        return cliente.leer(RadiografiaWebDto.serializer(), r, "radiografia")
    }

    override suspend fun borrarRadiografia(clave: String, radiografiaWebId: Long): Long =
        cliente.leerTodo(Eliminado.serializer(), cliente.delete("radiografias/$radiografiaWebId", encabezados = clave(clave))).id

    private companion object {
        const val PACIENTES = "pacientes"
        const val ENCABEZADO_CLAVE = "X-Salud360-Clave"
        const val CAMPO_ARCHIVO = "imagen"
    }
}
