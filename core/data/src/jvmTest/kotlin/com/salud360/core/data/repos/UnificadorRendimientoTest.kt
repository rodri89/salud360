package com.salud360.core.data.repos

import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/**
 * RNF de la spec 009 (T9): con 5000 registros de paciente en el dispositivo la limpieza completa termina en menos de 60 s y
 * la lista responde a una búsqueda por DNI en menos de 1 s. En JVM es una referencia (base SQLite en archivo, como el
 * dispositivo); en la web se mide a mano (M8).
 *
 * Datos generados: DNI ficticios `99NNNNNN` (fuera del rango de documentos emitidos) y nombres «PRUEBA».
 */
class UnificadorRendimientoTest {

    private val medicos = listOf("tobb-m1", "tobb-m2", "tobb-m3")
    private val conApi = setOf("pediatria", "clinica", "odontologia")

    @Test
    fun cinco_mil_registros_se_limpian_en_menos_de_un_minuto_y_la_busqueda_responde_en_menos_de_un_segundo() = runBlocking {
        val e = escena()
        val esperado = e.db.generar()
        assertEquals(TOTAL, e.db.pacientesQueries.pacientes().lista { it.id }.size, "la base generada")

        // Búsqueda con los 5000 registros todavía sin unir (como la ve la lista mientras corre la primera limpieza).
        medirBusquedas(e, "antes de unir")

        val (r, tiempo) = measureTimedValue { e.unificador.unificar() }
        println("Unificación de $TOTAL registros: $tiempo ($r)")
        assertTrue(tiempo < 60.seconds, "la limpieza completa tardó $tiempo (RNF: < 60 s)")
        assertEquals(esperado.absorbidos, r.absorbidos, "absorbidos")
        assertEquals(esperado.satelites, r.satelites, "satélites")
        assertEquals(0, r.omitidos, "omitidos")
        assertEquals(TOTAL - esperado.absorbidos, e.db.pacientesQueries.pacientes().lista { it.id }.size, "registros que quedan")
        assertEquals(
            (TOTAL - esperado.absorbidos - esperado.satelites).toLong(),
            e.repo.observarTotal(null, "").first(),
            "una fila por persona en la lista del administrador (RF-22)",
        )

        // Una segunda pasada (la de después de traer turnos y carteras) no cambia nada y también es rápida.
        val (r2, tiempo2) = measureTimedValue { e.unificador.unificar() }
        println("Segunda pasada: $tiempo2 ($r2)")
        assertTrue(tiempo2 < 60.seconds, "la segunda pasada tardó $tiempo2")
        assertEquals(ResultadoDeUnificacion(), r2, "idempotente")

        medirBusquedas(e, "después de unir")
    }

    /** Búsquedas por DNI con y sin puntos, por apellido y la página sin filtro, del médico y del administrador: cada una < 1 s. */
    private suspend fun medirBusquedas(e: Escena, momento: String) {
        val i = GRUPOS_DE_DOS + 7
        val dni = dniDe(i)
        val conPuntos = conPuntos(dni)
        // El médico que tiene en su lista al de turnos de ese grupo (después de unir, al que quedó).
        val suMedico = e.repo.vinculosDe("tobb-p$i").first().medicoId
        val mediciones = listOf(
            "buscar DNI con puntos (médico)" to suspend { e.repo.buscar(conPuntos, suMedico).size },
            "buscar DNI sin puntos (administrador)" to suspend { e.repo.buscar(dni).size },
            "buscar prefijo de DNI «99»" to suspend { e.repo.buscar("99").size },
            "buscar apellido" to suspend { e.repo.buscar("prueba", medicos[1]).size },
            "página de la lista por DNI (médico)" to suspend { e.repo.observarPagina(suMedico, conPuntos, 50).first().size },
            "total de la lista por DNI (médico)" to suspend { e.repo.observarTotal(suMedico, conPuntos).first().toInt() },
            "página de la lista sin filtro (administrador)" to suspend { e.repo.observarPagina(null, "", 50).first().size },
            "total de la lista sin filtro (administrador)" to suspend { e.repo.observarTotal(null, "").first().toInt() },
        )
        for ((nombre, consulta) in mediciones) {
            val (filas, tiempo) = measureTimedValue { consulta() }
            println("$momento · $nombre: $tiempo ($filas filas)")
            assertTrue(tiempo < 1.seconds, "$momento, $nombre tardó $tiempo (RNF: < 1 s)")
            assertTrue(filas > 0, "$momento, $nombre no encontró nada")
        }
    }

    // ---------- Datos generados ----------

    private data class Esperado(val absorbidos: Int, val satelites: Int)

    /**
     * 5000 registros: grupos unibles de dos (turnos + cartera de pediatría, DNI con puntos en la cartera) y de tres (más un alta
     * hecha en la app con una consulta ya enviada), fichas gemelas de pediatría, madre e hijo con el mismo DNI (no unibles),
     * grupos frenados por RF-10b (paciente pendiente de turnos, o consulta sin enviar de una HC sin ficha) y registros sueltos.
     */
    private suspend fun Salud360Db.generar(): Esperado {
        var n = 0
        var absorbidos = 0
        var satelites = 0
        transaction {
            fun medico() = medicos[n % medicos.size]
            // Grupos de dos unibles: el de cartera se absorbe en el de turnos (RF-6/RF-8).
            repeat(GRUPOS_DE_DOS) { i ->
                val dni = dniDe(i)
                paciente(Paciente("tobb-p$i", dni, "PACIENTE$i", "PRUEBA"), medico(), actualizado = 20)
                paciente(Paciente("hc-pediatria-p$i", conPuntos(dni), "PACIENTE$i", "PRUEBA", fechaNacimiento = fecha(i)), medico(), actualizado = 10)
                ficha("hc-pediatria-p$i", "pediatria", "$i")
                n += 2; absorbidos += 1
            }
            // Grupos de tres: turnos, cartera de clínica y un alta confirmada con una consulta enviada.
            repeat(GRUPOS_DE_TRES) { k ->
                val i = GRUPOS_DE_DOS + k
                val dni = dniDe(i)
                paciente(Paciente("tobb-p$i", dni, "PACIENTE$i", "PRUEBA", fechaNacimiento = fecha(i)), medico(), actualizado = 30)
                paciente(Paciente("hc-clinica-p$i", dni, "PACIENTE$i", "PRUEBA"), medico(), actualizado = 10)
                ficha("hc-clinica-p$i", "clinica", "$i")
                paciente(Paciente("uuid-alta-$i", "0$dni", "PACIENTE$i", "PRUEBA", telefono = "111"), medico(), actualizado = 20)
                consulta("c-$i", "uuid-alta-$i", "clinica", medico())
                n += 3; absorbidos += 2
            }
            // Fichas gemelas: dos fichas de pediatría con el mismo DNI → principal y satélite (RF-15).
            repeat(GEMELAS) { k ->
                val i = GRUPOS_DE_DOS + GRUPOS_DE_TRES + k
                val dni = dniDe(i)
                paciente(Paciente("hc-pediatria-p$i", dni, "PACIENTE$i", "PRUEBA"), medico(), actualizado = 10)
                ficha("hc-pediatria-p$i", "pediatria", "$i")
                paciente(Paciente("hc-pediatria-q$i", dni, "PACIENTE$i", "PRUEBA"), medico(), actualizado = 20)
                ficha("hc-pediatria-q$i", "pediatria", "${i + 100_000}")
                n += 2; satelites += 1
            }
            // Madre e hijo: mismo DNI, fechas distintas (RF-5): no se unen.
            repeat(MADRE_E_HIJO) { k ->
                val i = GRUPOS_DE_DOS + GRUPOS_DE_TRES + GEMELAS + k
                val dni = dniDe(i)
                paciente(Paciente("hc-clinica-p$i", dni, "MADRE$i", "PRUEBA", fechaNacimiento = LocalDate(1990, 1, 1)), medico())
                ficha("hc-clinica-p$i", "clinica", "$i")
                paciente(Paciente("hc-pediatria-p$i", dni, "HIJO$i", "PRUEBA", fechaNacimiento = LocalDate(2018, 1, 1)), medico())
                ficha("hc-pediatria-p$i", "pediatria", "$i")
                n += 2
            }
            // Frenados por RF-10b: la mitad con el alta pendiente de turnos, la otra con una consulta sin enviar y sin ficha.
            repeat(BLOQUEADOS) { k ->
                val i = GRUPOS_DE_DOS + GRUPOS_DE_TRES + GEMELAS + MADRE_E_HIJO + k
                val dni = dniDe(i)
                paciente(Paciente("tobb-p$i", dni, "PACIENTE$i", "PRUEBA"), medico(), actualizado = 20)
                if (k % 2 == 0) {
                    paciente(Paciente("uuid-alta-$i", dni, "PACIENTE$i", "PRUEBA"), medico(), dirty = true)
                } else {
                    consulta("c-$i", "tobb-p$i", "pediatria", medico(), dirty = true)
                    paciente(Paciente("hc-pediatria-p$i", dni, "PACIENTE$i", "PRUEBA"), medico(), actualizado = 10)
                    ficha("hc-pediatria-p$i", "pediatria", "$i")
                }
                n += 2
            }
            // Sueltos hasta completar los 5000.
            var i = GRUPOS_DE_DOS + GRUPOS_DE_TRES + GEMELAS + MADRE_E_HIJO + BLOQUEADOS
            while (n < TOTAL) {
                paciente(Paciente("tobb-p$i", dniDe(i), "PACIENTE$i", "PRUEBA", fechaNacimiento = fecha(i)), medico())
                n += 1; i += 1
            }
        }
        return Esperado(absorbidos, satelites)
    }

    private fun dniDe(i: Int) = (99_000_000 + i).toString()
    private fun conPuntos(dni: String) = "${dni.substring(0, 2)}.${dni.substring(2, 5)}.${dni.substring(5)}"
    private fun fecha(i: Int) = LocalDate(1950 + i % 70, 1 + i % 12, 1 + i % 28)

    private suspend fun Salud360Db.paciente(p: Paciente, medicoId: String, actualizado: Long = 1L, dirty: Boolean = false) {
        pacientesQueries.upsertPaciente(p.toRow(actualizado, dirty = dirty))
        pacientesQueries.upsertMedicoPaciente(MedicoPaciente(medicoId, p.id).toRow(1L, dirty = false))
    }

    private suspend fun Salud360Db.ficha(pacienteId: String, especialidad: String, ficha: String) =
        pacientesQueries.upsertPacienteExtra(
            PacienteExtra(pacienteId, especialidad, PacientesHcRepository.EXTRA_HC_PACIENTE_ID, ficha).toRow(1L, dirty = false),
        )

    private suspend fun Salud360Db.consulta(id: String, pacienteId: String, especialidad: String, medicoId: String, dirty: Boolean = false) =
        historiaClinicaQueries.upsertConsulta(
            Consulta(id, pacienteId, medicoId, especialidad, "control", LocalDate(2026, 3, 10)).toRow(1L, dirty = dirty),
        )

    private data class Escena(val db: Salud360Db, val repo: PacientesRepository, val unificador: UnificadorDePacientes)

    private suspend fun escena(): Escena {
        val archivo = File.createTempFile("salud360-rendimiento", ".db").also { it.delete(); it.deleteOnExit() }
        val db = createDatabase(DriverFactory(archivo.absolutePath))
        val repo = PacientesRepository(db)
        return Escena(db, repo, UnificadorDePacientes(db, repo, PacientesEnUso(), conApi))
    }

    private companion object {
        const val TOTAL = 5000
        const val GRUPOS_DE_DOS = 1000
        const val GRUPOS_DE_TRES = 300
        const val GEMELAS = 200
        const val MADRE_E_HIJO = 100
        const val BLOQUEADOS = 100
    }
}
