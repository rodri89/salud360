package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Qué ficha se abre de una HC con fichas gemelas (spec 009, T8; RF-16, RF-18, RF-18b, D7): [EleccionDeFicha] lee el grupo
 * (principal + satélites) de la base, decide con [fichaAAbrir] y guarda la elección por médico (`dirty = 0`).
 *
 * Base temporal en archivo (nunca la del dispositivo). DNI ficticios `99000xxx` y nombres «PRUEBA».
 */
class EleccionDeFichaTest {

    private val medico = "tobb-m1"
    private val otroMedico = "tobb-m2"

    // ---- Sin fichas gemelas: como hoy ----

    @Test
    fun una_sola_ficha_abre_el_registro_sin_cartel() = runBlocking<Unit> {
        val e = escena()
        e.db.paciente("tobb-p1")
        e.db.ficha("tobb-p1", "pediatria", "20")

        val r = e.eleccion.abrir("tobb-p1", "pediatria", medico)

        assertEquals("tobb-p1", r.principal)
        val abrir = assertIs<FichaAAbrir.Abrir>(r.decision)
        assertEquals("tobb-p1", abrir.opcion.registroId)
        assertEquals(false, abrir.conCartel)
    }

    @Test
    fun sin_ficha_de_esa_hc_abre_el_principal_como_hoy() = runBlocking<Unit> {
        val e = escena()
        e.db.paciente("tobb-p1")

        val r = e.eleccion.abrir("tobb-p1", "odontologia", medico)

        assertEquals("tobb-p1", r.principal)
        assertIs<FichaAAbrir.SinFicha>(r.decision)
    }

    // ---- RF-16: varias fichas sin elegir ----

    @Test
    fun fichas_gemelas_sin_elegir_preguntan_entre_todas() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()

        val r = e.eleccion.abrir("tobb-p1", "pediatria", medico)

        assertEquals("tobb-p1", r.principal)
        val preguntar = assertIs<FichaAAbrir.Preguntar>(r.decision)
        assertEquals(listOf("20" to "tobb-p1", "31" to "hc-pediatria-p31"), preguntar.opciones.map { it.ficha to it.registroId })
        assertEquals("ANA PRUEBA", preguntar.opciones.first().nombre)
        assertEquals("01/03/2015", preguntar.opciones.first().nacimiento)
    }

    @Test
    fun abrir_por_el_satelite_lleva_al_grupo_del_principal() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()

        val r = e.eleccion.abrir("hc-pediatria-p31", "pediatria", medico)

        assertEquals("tobb-p1", r.principal)
        assertEquals(2, assertIs<FichaAAbrir.Preguntar>(r.decision).opciones.size)
    }

    @Test
    fun abrir_por_un_registro_absorbido_lleva_al_que_quedo() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        e.db.extra("uuid-viejo", EXTRA_UNION, EXTRA_UNIDO_A, "tobb-p1")

        val r = e.eleccion.abrir("uuid-viejo", "pediatria", medico)

        assertEquals("tobb-p1", r.principal)
        assertIs<FichaAAbrir.Preguntar>(r.decision)
    }

    @Test
    fun una_hc_que_solo_tiene_el_satelite_abre_el_satelite_sin_preguntar() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        e.db.ficha("hc-pediatria-p31", "clinica", "77")

        val abrir = assertIs<FichaAAbrir.Abrir>(e.eleccion.abrir("tobb-p1", "clinica", medico).decision)

        assertEquals("hc-pediatria-p31", abrir.opcion.registroId)
        assertEquals(false, abrir.conCartel)
    }

    // ---- RF-18 y D7: la elegida, por médico ----

    @Test
    fun la_elegida_se_abre_directo_con_el_cartel_y_solo_para_ese_medico() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()

        e.eleccion.elegir("tobb-p1", "pediatria", medico, "hc-pediatria-p31")

        val abrir = assertIs<FichaAAbrir.Abrir>(e.eleccion.abrir("tobb-p1", "pediatria", medico).decision)
        assertEquals("hc-pediatria-p31", abrir.opcion.registroId)
        assertEquals(2 to 2, abrir.numero to abrir.total)
        assertTrue(abrir.conCartel)
        assertIs<FichaAAbrir.Preguntar>(e.eleccion.abrir("tobb-p1", "pediatria", otroMedico).decision, "otro médico elige la suya")
        val fila = e.db.pacientesQueries.extraPorClave("tobb-p1", "pediatria", claveDeFichaElegida(medico)).uno { it }!!
        assertEquals("hc-pediatria-p31", fila.valor)
        assertEquals(0L, fila.dirty, "la elección nunca sale del dispositivo")
    }

    @Test
    fun hepatologia_guarda_y_lee_la_eleccion_de_la_hc_general() = runBlocking<Unit> {
        val e = escena()
        e.db.paciente("tobb-p1")
        e.db.ficha("tobb-p1", "clinica", "5")
        e.db.paciente("hc-clinica-p6", actualizado = 2)
        e.db.ficha("hc-clinica-p6", "clinica", "6")
        e.db.extra("hc-clinica-p6", EXTRA_UNION, EXTRA_GEMELA_DE, "tobb-p1")

        e.eleccion.elegir("tobb-p1", "hepatologia", medico, "hc-clinica-p6")

        val abrir = assertIs<FichaAAbrir.Abrir>(e.eleccion.abrir("tobb-p1", "clinica", medico).decision)
        assertEquals("hc-clinica-p6", abrir.opcion.registroId)
    }

    // ---- RF-18b: la elegida ya no está ----

    @Test
    fun si_la_elegida_ya_no_tiene_ficha_y_queda_una_se_abre_sin_cartel_y_se_olvida() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        e.eleccion.elegir("tobb-p1", "pediatria", medico, "hc-pediatria-p31")
        e.db.sinFicha("hc-pediatria-p31", "pediatria")

        val abrir = assertIs<FichaAAbrir.Abrir>(e.eleccion.abrir("tobb-p1", "pediatria", medico).decision)

        assertEquals("tobb-p1", abrir.opcion.registroId)
        assertEquals(false, abrir.conCartel)
        assertNull(e.db.elegida("tobb-p1", "pediatria", medico), "la elección se olvida")
        assertTrue(e.db.pacientesQueries.pacienteExtrasDirty().lista { it }.isEmpty(), "olvidarla tampoco sale del dispositivo")
    }

    @Test
    fun si_la_elegida_ya_no_esta_y_quedan_varias_se_vuelve_a_preguntar() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        e.db.paciente("hc-pediatria-p40", actualizado = 3)
        e.db.ficha("hc-pediatria-p40", "pediatria", "40")
        e.db.extra("hc-pediatria-p40", EXTRA_UNION, EXTRA_GEMELA_DE, "tobb-p1")
        e.eleccion.elegir("tobb-p1", "pediatria", medico, "hc-pediatria-p31")
        e.db.sinFicha("hc-pediatria-p31", "pediatria")

        val preguntar = assertIs<FichaAAbrir.Preguntar>(e.eleccion.abrir("tobb-p1", "pediatria", medico).decision)

        assertEquals(listOf("tobb-p1", "hc-pediatria-p40"), preguntar.opciones.map { it.registroId })
        assertNull(e.db.elegida("tobb-p1", "pediatria", medico))
        // Se puede volver a elegir después de olvidar.
        e.eleccion.elegir("tobb-p1", "pediatria", medico, "hc-pediatria-p40")
        assertEquals("hc-pediatria-p40", assertIs<FichaAAbrir.Abrir>(e.eleccion.abrir("tobb-p1", "pediatria", medico).decision).opcion.registroId)
    }

    @Test
    fun un_satelite_dado_de_baja_no_es_opcion() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        val fila = e.db.pacientesQueries.pacientePorId("hc-pediatria-p31").uno { it }!!
        e.db.pacientesQueries.upsertPaciente(fila.copy(deleted = 1L))

        val abrir = assertIs<FichaAAbrir.Abrir>(e.eleccion.abrir("tobb-p1", "pediatria", medico).decision)

        assertEquals("tobb-p1", abrir.opcion.registroId)
    }

    // ---- La ficha del paciente (RF-16: nada de la HC hasta elegir; después, solo la elegida) ----

    @Test
    fun sin_satelites_la_ficha_del_paciente_queda_como_hoy() = runBlocking<Unit> {
        val e = escena()
        e.db.paciente("tobb-p1")
        e.db.ficha("tobb-p1", "pediatria", "20")

        assertEquals(RegistrosDeLaFicha(listOf("tobb-p1"), emptyMap()), e.eleccion.paraLaFicha("tobb-p1", listOf("pediatria", "clinica"), medico))
    }

    @Test
    fun con_fichas_gemelas_la_ficha_del_paciente_sigue_la_eleccion_de_cada_hc() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        e.db.ficha("tobb-p1", "clinica", "5")

        val antes = e.eleccion.paraLaFicha("tobb-p1", listOf("pediatria", "clinica", "odontologia"), medico)
        assertEquals(listOf("tobb-p1", "hc-pediatria-p31"), antes.registros)
        assertEquals(mapOf("pediatria" to null, "clinica" to "tobb-p1", "odontologia" to "tobb-p1"), antes.registroPorHc)

        e.eleccion.elegir("tobb-p1", "pediatria", medico, "hc-pediatria-p31")

        val despues = e.eleccion.paraLaFicha("tobb-p1", listOf("pediatria", "clinica", "odontologia"), medico)
        assertEquals("hc-pediatria-p31", despues.registroPorHc["pediatria"])
        assertEquals(null, e.eleccion.paraLaFicha("tobb-p1", listOf("pediatria"), otroMedico).registroPorHc["pediatria"], "D7")
    }

    @Test
    fun la_ficha_del_paciente_se_actualiza_al_elegir() = runBlocking<Unit> {
        val e = escena()
        e.gemelas()
        val flujo = e.eleccion.observarParaLaFicha("tobb-p1", listOf("pediatria"), medico)
        assertEquals(mapOf("pediatria" to null), flujo.first().registroPorHc)

        e.eleccion.elegir("tobb-p1", "pediatria", medico, "hc-pediatria-p31")

        withTimeout(5_000) { flujo.first { it.registroPorHc["pediatria"] == "hc-pediatria-p31" } }
        Unit
    }

    // ---- Escena ----

    private class Escena(val db: Salud360Db, val eleccion: EleccionDeFicha) {
        /** tobb-p1 (ficha 20 de pediatría) con su satélite hc-pediatria-p31 (ficha 31). */
        suspend fun gemelas() {
            db.paciente("tobb-p1", nombre = "ANA", nacimiento = LocalDate(2015, 3, 1))
            db.ficha("tobb-p1", "pediatria", "20")
            db.paciente("hc-pediatria-p31", nombre = "ANITA", actualizado = 2)
            db.ficha("hc-pediatria-p31", "pediatria", "31")
            db.extra("hc-pediatria-p31", EXTRA_UNION, EXTRA_GEMELA_DE, "tobb-p1")
        }
    }

    private suspend fun escena(): Escena {
        val archivo = File.createTempFile("salud360-eleccion", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        return Escena(db, EleccionDeFicha(db))
    }
}

private suspend fun Salud360Db.paciente(id: String, nombre: String = "ANA", nacimiento: LocalDate? = null, actualizado: Long = 1L) =
    pacientesQueries.upsertPaciente(Paciente(id, "99000101", nombre, "PRUEBA", fechaNacimiento = nacimiento).toRow(actualizado, dirty = false))

private suspend fun Salud360Db.extra(pacienteId: String, especialidad: String, clave: String, valor: String) =
    pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, clave, valor).toRow(1L, dirty = false))

private suspend fun Salud360Db.ficha(pacienteId: String, especialidad: String, ficha: String) =
    extra(pacienteId, especialidad, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, ficha)

/** La HC descartó el vínculo con la ficha (por su regla, RF-13): la fila queda dada de baja. */
private suspend fun Salud360Db.sinFicha(pacienteId: String, especialidad: String) =
    pacientesQueries.upsertPacienteExtra(PacienteExtra(pacienteId, especialidad, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, "").toRow(5L, deleted = true, dirty = false))

private suspend fun Salud360Db.elegida(principal: String, especialidad: String, medicoId: String): String? =
    pacientesQueries.extraPorClave(principal, especialidad, claveDeFichaElegida(medicoId)).uno { it }?.takeIf { it.deleted == 0L }?.valor
