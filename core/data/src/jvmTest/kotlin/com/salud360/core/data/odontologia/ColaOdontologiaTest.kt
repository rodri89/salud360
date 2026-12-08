package com.salud360.core.data.odontologia

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La cola de envíos de odontología guardada en el dispositivo (spec 104, T13, RF-32, RF-36): en `paciente_extra` del paciente,
 * especialidad `odontologia`, con `dirty = 0`; sobrevive a cerrar la app y no toca lo de la 101 ni lo de la 102. Base temporal,
 * datos inventados.
 */
class ColaOdontologiaTest {
    private val archivo = File.createTempFile("salud360-cola-odo", ".db").also { it.delete(); it.deleteOnExit() }

    private fun conBase(bloque: suspend (Salud360Db) -> Unit) = runBlocking {
        val driver = DriverFactory(archivo.absolutePath).createDriver()
        try {
            bloque(Salud360Db(driver))
        } finally {
            driver.close()
        }
    }

    private fun envio(clave: String, accion: AccionOdontologia, dato: String, orden: Long, paciente: String = "p1", datos: Map<String, String> = emptyMap()) =
        EnvioOdontologia(clave, accion, paciente, dato, "odw-c43", datos, orden)

    private val registro101 = RegistroClinico("3f2a9c1e-0000-4000-8000-000000000001", "p1", "c101", "odontologia", "odo_alerta", campos = mapOf("alerta" to "si"))
    private val ficha102 = PacienteExtra("p1", "odontologia", "hc_paciente_id", "1")

    private suspend fun Salud360Db.preparar() {
        pacientesQueries.upsertPaciente(Paciente(id = "p1", dni = "30111222", nombre = "Ana", apellido = "Prueba").toRow(1, dirty = false))
        pacientesQueries.upsertPaciente(Paciente(id = "p2", dni = "30111333", nombre = "Beto", apellido = "Prueba").toRow(1, dirty = false))
        historiaClinicaQueries.upsertRegistro(registro101.toRow(1, dirty = true))
        pacientesQueries.upsertPacienteExtra(ficha102.toRow(1, dirty = false))
    }

    @Test
    fun guarda_lee_en_orden_actualiza_y_quita_con_dirty_0() = conBase { db ->
        db.preparar()
        val cola = ColaOdontologia(db) { 100L }
        val b = envio("k2", AccionOdontologia.PLAN_TEXTO, "odw-p3", 2, datos = mapOf("trabajo_realizar" to "Corona"))
        val a = envio("k1", AccionOdontologia.ALERTA, "odw-alerta-1", 1, datos = mapOf("alerta" to "si", "alerta_descripcion" to ""))
        cola.guardar(b)
        cola.guardar(a)
        assertEquals(listOf(a, b), cola.envios("p1"))
        assertEquals(a, cola.envio("p1", "k1"))

        cola.actualizar("p1", "k1") { it.copy(estado = EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), intentos = 1) }
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, false), cola.envio("p1", "k1")!!.estado)
        assertEquals(1, cola.envio("p1", "k1")!!.intentos)

        cola.quitar("p1", "k2")
        assertNull(cola.envio("p1", "k2"))
        assertEquals(listOf("k1"), cola.envios("p1").map { it.clave })
        // Nada de la cola queda para el motor de sincronización general (RF-36).
        assertTrue(db.pacientesQueries.pacienteExtrasDirty().lista { it.toModel() }.none { it.clave.startsWith(PREFIJO_COLA_ODONTOLOGIA) })
    }

    @Test
    fun sumar_junta_lo_que_no_salio_y_deja_lo_que_salio() = conBase { db ->
        db.preparar()
        val cola = ColaOdontologia(db) { 100L }
        cola.sumar(envio("k1", AccionOdontologia.ALERTA, "odw-alerta-1", 1, datos = mapOf("alerta" to "si")))
        cola.sumar(envio("k2", AccionOdontologia.ALERTA, "odw-alerta-1", 2, datos = mapOf("alerta" to "no")))
        assertEquals(listOf("k1" to mapOf("alerta" to "no")), cola.envios("p1").map { it.clave to it.datos })

        cola.sumar(envio("k3", AccionOdontologia.PLAN_ALTA, "odp-p1", 3, datos = mapOf("trabajo_realizar" to "x", "fecha" to "2026-11-01")))
        cola.sumar(envio("k4", AccionOdontologia.PLAN_BAJA, "odp-p1", 4))
        assertEquals(listOf("k1"), cola.envios("p1").map { it.clave }, "la baja de lo que nunca salió no manda nada")
    }

    @Test
    fun cada_paciente_tiene_su_cola_y_se_sabe_quien_tiene_envios() = conBase { db ->
        db.preparar()
        val cola = ColaOdontologia(db) { 100L }
        cola.guardar(envio("k1", AccionOdontologia.ALERTA, "odw-alerta-1", 1))
        cola.guardar(envio("k2", AccionOdontologia.ALERTA, "odw-alerta-2", 1, paciente = "p2"))
        assertEquals(setOf("p1", "p2"), cola.pacientesConEnvios())
        assertEquals(listOf("k2"), cola.envios("p2").map { it.clave })
        cola.quitar("p2", "k2")
        assertEquals(setOf("p1"), cola.pacientesConEnvios())
        assertEquals(listOf("k1"), cola.observar("p1").first().map { it.clave })
    }

    @Test
    fun la_cola_sobrevive_a_cerrar_y_reabrir_la_base() {
        val e = envio("k1", AccionOdontologia.TRABAJO_EDITAR, "odw-t26", 7, datos = mapOf("debe" to "1500.50", "haber" to "-250.50", "haber_sin_tocar" to "1"))
            .copy(estado = EstadoEnvioOdontologia.Conflicto("2026-11-22 16:37:48"), intentos = 3)
        conBase { db ->
            db.preparar()
            ColaOdontologia(db) { 100L }.guardar(e)
        }
        conBase { db -> assertEquals(listOf(e), ColaOdontologia(db) { 200L }.envios("p1")) }
    }

    @Test
    fun no_toca_lo_de_la_101_ni_lo_de_la_102() = conBase { db ->
        db.preparar()
        val cola = ColaOdontologia(db) { 100L }
        cola.guardar(envio("k1", AccionOdontologia.ALERTA, "odw-alerta-1", 1))
        cola.sumar(envio("k2", AccionOdontologia.PLAN_ALTA, "odp-p1", 2))
        cola.quitar("p1", "k1")
        cola.sumar(envio("k3", AccionOdontologia.PLAN_BAJA, "odp-p1", 3))
        assertEquals(listOf(registro101), db.historiaClinicaQueries.registrosDePaciente("p1", "odontologia", "odo_alerta").lista { it.toModel() })
        assertEquals(1, db.historiaClinicaQueries.registrosDirty().lista { it.id }.size, "lo de la 101 sigue dirty como estaba")
        assertEquals(listOf(ficha102), db.pacientesQueries.extrasDePaciente("p1", "odontologia").lista { it.toModel() })
    }

    @Test
    fun el_paciente_de_un_envio_es_el_de_su_fila_aunque_el_json_nombre_a_otro() = conBase { db ->
        // Spec 009 (RF-9, RF-10): una fila que pasó a otro registro con el JSON del absorbido es de quien la tiene.
        db.preparar()
        val fila = filaDeEnvio(envio("k1", AccionOdontologia.ALERTA, "odw-alerta-1", 1, paciente = "p2")).copy(pacienteId = "p1")
        db.pacientesQueries.upsertPacienteExtra(fila.toRow(1, dirty = false))
        val cola = ColaOdontologia(db) { 100L }
        assertEquals(listOf("p1"), cola.envios("p1").map { it.pacienteId })
        cola.actualizar("p1", "k1") { it.copy(intentos = 1) }
        assertEquals(emptyList(), cola.envios("p2"), "reescribirlo no lo devuelve al otro registro")
        assertEquals(listOf("p1" to 1), cola.envios("p1").map { it.pacienteId to it.intentos })
    }

    @Test
    fun una_fila_de_la_cola_que_no_se_entiende_no_rompe_la_lectura() = conBase { db ->
        db.preparar()
        db.pacientesQueries.upsertPacienteExtra(PacienteExtra("p1", "odontologia", "${PREFIJO_COLA_ODONTOLOGIA}roto", "{no es json").toRow(1, dirty = false))
        val cola = ColaOdontologia(db) { 100L }
        cola.guardar(envio("k1", AccionOdontologia.ALERTA, "odw-alerta-1", 1))
        assertEquals(listOf("k1"), cola.envios("p1").map { it.clave })
    }
}
