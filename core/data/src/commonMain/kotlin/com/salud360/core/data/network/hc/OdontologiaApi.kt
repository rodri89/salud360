package com.salud360.core.data.network.hc

import com.salud360.core.data.network.TobbException
import kotlinx.serialization.builtins.ListSerializer

/**
 * La API de la HC de odontología para el médico (spec 102, RF-8 a RF-12): **solo lectura**, todo por `GET`. Si falla lanza
 * [TobbException] con su estado y su código (`sin_token`, `token`, `hc_no_habilitada`, `medico_no_vinculado`,
 * `medico_duplicado`, `licencia_vencida` con la `licencia` en [TobbException.cuerpo], `sin_permiso`, `no_corresponde`,
 * `archivo_no_encontrado`, `dni_invalido`, `demasiados_pedidos`, `tobb_caido`, o `red` sin conexión), en un solo pedido:
 * no reintenta solo. Es una interfaz para probar sin red.
 */
interface OdontologiaApi {
    /** `GET auth/perfil`: el médico resuelto y su licencia de odontología (RF-8). */
    suspend fun perfil(): PerfilOdontologiaDto

    /** `GET pacientes?desde=&limite=`: una página de la cartera del médico (RF-9). */
    suspend fun pagina(desde: Int, limite: Int): PaginaCartera

    /** `GET pacientes?dni=`: las fichas activas de la cartera con ese DNI (RF-22); el servidor lo compara como número. */
    suspend fun buscarPorDni(dni: String): List<HcPacienteFicha>

    /** `GET pacientes/{id}/historia`: las cinco secciones y las consultas listadas, en un pedido (RF-10). */
    suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto

    /** `GET radiografias/{id}/archivo`: los bytes de la imagen, ZIP o RAR (RF-11). */
    suspend fun archivo(radiografiaWebId: Long): ByteArray

    /** Spec 103 (RF-2): `GET deudores`, el listado del médico en un pedido. Por omisión (las falsas de los tests), no lo tiene. */
    suspend fun deudores(): DeudoresDto = throw TobbException(404, null, "La web de odontología no tiene el listado de deudores")
}

/**
 * Las licencias de odontología del panel del administrador (RF-35, RF-36). Es lo único de esta API que escribe en la web, y
 * solo lo acepta el administrador de Salud 360 (si no, `403 sin_permiso`). Va aparte de [OdontologiaApi] para que lo del
 * médico no tenga en la mano cómo escribir.
 */
interface LicenciasOdontologiaApi {
    /** `GET licencias`. */
    suspend fun licencias(): LicenciasOdontologiaDto

    /**
     * `PUT licencias/{medicoIdTobb}`: la web edita la primera fila del médico o crea una si no tiene (nunca una segunda) y
     * devuelve cómo quedó. Errores: `422 datos_invalidos`, `404 medico_no_vinculado`, `409 medico_duplicado`.
     */
    suspend fun guardar(medicoIdTobb: Long, licencia: HcLicenciaRequest): LicenciaOdontologiaDto
}

/** [OdontologiaApi] contra el Laravel de odontología. */
class OdontologiaApiRemota(private val cliente: HcApiClient) : OdontologiaApi {
    override suspend fun perfil(): PerfilOdontologiaDto =
        cliente.leer(PerfilOdontologiaDto.serializer(), cliente.get("auth/perfil"), "perfil")

    override suspend fun pagina(desde: Int, limite: Int): PaginaCartera =
        cliente.leerTodo(HcCarteraPagina.serializer(), cliente.get(RUTA_PACIENTES, mapOf("desde" to desde, "limite" to limite)))
            .let { PaginaCartera(it.pacientes, it.hayMas != 0) }

    override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> =
        cliente.leer(ListSerializer(HcPacienteFicha.serializer()), cliente.get(RUTA_PACIENTES, mapOf("dni" to dni)), "pacientes")

    override suspend fun historia(pacienteWebId: Long): HistoriaOdontologiaDto =
        cliente.leerTodo(HistoriaOdontologiaDto.serializer(), cliente.get("$RUTA_PACIENTES/$pacienteWebId/historia"))

    override suspend fun archivo(radiografiaWebId: Long): ByteArray = cliente.descargar("radiografias/$radiografiaWebId/archivo")

    override suspend fun deudores(): DeudoresDto = cliente.leerTodo(DeudoresDto.serializer(), cliente.get("deudores"))

    private companion object {
        const val RUTA_PACIENTES = "pacientes"
    }
}

/**
 * La cartera de odontología como [PacientesHcApi], para `PacientesHcRepository` con la estrategia por DNI (spec 102, RF-22,
 * RF-27): pagina y busca por DNI. Odontología no resuelve pacientes (no tiene `pacientes/resolver`): pedirlo es un error.
 */
class PacientesOdontologiaApi(private val api: OdontologiaApi) : PacientesHcApi {
    override suspend fun pagina(desde: Int, limite: Int): PaginaCartera = api.pagina(desde, limite)

    override suspend fun buscarPorDni(dni: String): List<HcPacienteFicha> = api.buscarPorDni(dni)

    override suspend fun resolver(pedido: HcPacienteRequest, elegida: Long?): HcResolverRespuesta =
        throw TobbException(0, "sin_resolver", "La historia clínica de odontología vincula pacientes solo por DNI")
}

/** [LicenciasOdontologiaApi] contra el Laravel de odontología, con el token del administrador. */
class LicenciasOdontologiaApiRemota(private val cliente: HcApiClient) : LicenciasOdontologiaApi {
    override suspend fun licencias(): LicenciasOdontologiaDto =
        cliente.leerTodo(LicenciasOdontologiaDto.serializer(), cliente.get(RUTA))

    override suspend fun guardar(medicoIdTobb: Long, licencia: HcLicenciaRequest): LicenciaOdontologiaDto =
        cliente.leer(
            LicenciaOdontologiaDto.serializer(),
            cliente.put("$RUTA/$medicoIdTobb", cliente.cuerpo(HcLicenciaRequest.serializer(), licencia)),
            "licencia",
        )

    private companion object {
        const val RUTA = "licencias"
    }
}
