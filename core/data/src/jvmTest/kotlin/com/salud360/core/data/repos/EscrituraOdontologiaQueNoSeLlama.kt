package com.salud360.core.data.repos

import com.salud360.core.data.network.hc.AlertaWebDto
import com.salud360.core.data.network.hc.BajaConSaldosDto
import com.salud360.core.data.network.hc.CambioDelPlan
import com.salud360.core.data.network.hc.ConsultaOdontologiaWebDto
import com.salud360.core.data.network.hc.CuotaWebDto
import com.salud360.core.data.network.hc.OdontogramaWebDto
import com.salud360.core.data.network.hc.OdontologiaEscrituraApi
import com.salud360.core.data.network.hc.PlanWebDto
import com.salud360.core.data.network.hc.RadiografiaWebDto
import com.salud360.core.data.network.hc.TrabajoEscritoDto
import com.salud360.core.data.odontologia.MontoAEnviar
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject

/** La API de escritura de odontología para los tests en los que nadie tiene que escribir en la web: anota y falla. */
class EscrituraOdontologiaQueNoSeLlama : OdontologiaEscrituraApi {
    val llamadas = mutableListOf<String>()
    private fun llamado(que: String): Nothing {
        llamadas += que
        error("no tenía que escribir en la web: $que")
    }

    override suspend fun crearFicha(clave: String, datos: Map<String, String>): com.salud360.core.data.network.hc.HcPacienteFicha = llamado("crearFicha")
    override suspend fun crearConsulta(clave: String, pacienteWebId: Long): ConsultaOdontologiaWebDto = llamado("crearConsulta")
    override suspend fun guardarAlerta(clave: String, pacienteWebId: Long, alerta: String, descripcion: String, consultaWebId: Long, version: String?, forzar: Boolean): AlertaWebDto = llamado("guardarAlerta")
    override suspend fun guardarOdontograma(clave: String, pacienteWebId: Long, cuadrados: JsonObject, circulos: JsonObject, tiempoEstimado: String, planTratamiento: String, consultaWebId: Long, version: String?, forzar: Boolean): OdontogramaWebDto = llamado("guardarOdontograma")
    override suspend fun agregarPlan(clave: String, pacienteWebId: Long, trabajoRealizar: String, fecha: LocalDate, consultaWebId: Long): PlanWebDto = llamado("agregarPlan")
    override suspend fun cambiarPlan(clave: String, planWebId: Long, cambio: CambioDelPlan): PlanWebDto = llamado("cambiarPlan")
    override suspend fun borrarPlan(clave: String, planWebId: Long): Long = llamado("borrarPlan")
    override suspend fun agregarTrabajo(clave: String, pacienteWebId: Long, fecha: LocalDate, trabajoRealizado: String, debe: String, haber: String, consultaWebId: Long): TrabajoEscritoDto = llamado("agregarTrabajo")
    override suspend fun cambiarTrabajo(clave: String, trabajoWebId: Long, fecha: LocalDate, trabajoRealizado: String, debe: MontoAEnviar, haber: MontoAEnviar, consultaWebId: Long): TrabajoEscritoDto = llamado("cambiarTrabajo")
    override suspend fun borrarTrabajo(clave: String, trabajoWebId: Long): BajaConSaldosDto = llamado("borrarTrabajo")
    override suspend fun subirRadiografia(clave: String, pacienteWebId: Long, nombre: String, bytes: ByteArray, titulo: String, descripcion: String, consultaWebId: Long): RadiografiaWebDto = llamado("subirRadiografia")
    override suspend fun borrarRadiografia(clave: String, radiografiaWebId: Long): Long = llamado("borrarRadiografia")
    override suspend fun guardarSeccionDeUnaFila(clave: String, seccion: SeccionDeUnaFila, pacienteWebId: Long, datos: Map<String, String>, consultaWebId: Long): JsonObject = llamado("guardarSeccionDeUnaFila")
    override suspend fun agregarCuota(clave: String, pacienteWebId: Long, campos: Map<String, String>, consultaWebId: Long): CuotaWebDto = llamado("agregarCuota")
    override suspend fun generarCuotas(clave: String, pacienteWebId: Long, cuotas: List<Map<String, String>>, consultaWebId: Long): List<CuotaWebDto> = llamado("generarCuotas")
    override suspend fun cambiarCuota(clave: String, cuotaWebId: Long, campos: Map<String, String>, consultaWebId: Long): CuotaWebDto = llamado("cambiarCuota")
    override suspend fun borrarCuota(clave: String, cuotaWebId: Long): Long = llamado("borrarCuota")
}
