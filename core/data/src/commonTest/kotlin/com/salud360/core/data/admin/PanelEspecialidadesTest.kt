package com.salud360.core.data.admin

import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.AltaDeEspecialidad
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 007 (T9, RF-13 a RF-30): la pestaña «Especialidades». Alta en turnos con duplicado antes de pedir, avisos de creada y
 * reactivada, «Desactivar» con confirmación (cantidad y origen), «Activar» directo, en curso sin doble toque, errores con su
 * motivo y «Actualizar» cuando la lista estaba vieja. Tiempo virtual; datos inventados.
 */
class PanelEspecialidadesTest {
    private fun esp(n: Long, nombre: String, activo: Boolean = true) = EspecialidadTurnos(TobbIds.especialidad(n), nombre, activo = activo)

    private class Turnos {
        var elegibles = listOf(EspecialidadTurnos(TobbIds.especialidad(1), "Pediatría"))
        var alta: suspend (String) -> AltaDeEspecialidad = { AltaDeEspecialidad(false, EspecialidadTurnos(TobbIds.especialidad(23), it.trim())) }
        var cambio: suspend (Id, Boolean) -> EspecialidadTurnos = { id, a -> EspecialidadTurnos(id, "Pediatría", activo = a) }
        var medicosTurnos = mapOf<Id, Int>()
        var medicosLocales = 0
        val altas = mutableListOf<String>()
        val cambios = mutableListOf<Pair<Id, Boolean>>()
        var actualizaciones = 0
        val avisos = mutableListOf<Pair<String, Boolean>>()
    }

    private fun TestScope.panel(t: Turnos) = PanelEspecialidades(
        scope = this,
        elegibles = { t.elegibles },
        crear = { t.altas += it; t.alta(it) },
        cambiarActivo = { id, a -> t.cambios += id to a; t.cambio(id, a) },
        medicosSegunTurnos = { t.medicosTurnos },
        medicosLocales = { t.medicosLocales },
        actualizar = { t.actualizaciones++ },
        avisar = { texto, error -> t.avisos += texto to error },
    )

    // ---------- Alta (RF-13 a RF-21) ----------

    @Test
    fun agregar_pide_a_turnos_avisa_y_vacia_solo_si_salio() = runTest {
        val t = Turnos()
        val p = panel(t)
        var vaciado = false
        p.agregar("  Cardiología ") { vaciado = true }
        assertTrue(p.agregando.value)
        runCurrent()
        assertEquals(listOf("  Cardiología "), t.altas)
        assertEquals(listOf("Especialidad «Cardiología» agregada en turnos" to false), t.avisos)
        assertTrue(vaciado)
        assertFalse(p.agregando.value)
    }

    @Test
    fun la_reactivacion_tiene_su_aviso() = runTest {
        val t = Turnos().apply { alta = { AltaDeEspecialidad(true, EspecialidadTurnos(TobbIds.especialidad(7), "Odontología")) } }
        panel(t).agregar("odontologia") {}
        runCurrent()
        assertEquals("Se reactivó la especialidad «Odontología» en turnos" to false, t.avisos.single())
    }

    @Test
    fun una_activa_vigente_con_el_mismo_nombre_no_se_pide() = runTest {
        val t = Turnos()
        var vaciado = false
        panel(t).agregar(" PEDIATRIA ") { vaciado = true }
        runCurrent()
        assertTrue(t.altas.isEmpty())
        assertEquals("Ya existe la especialidad «Pediatría»" to true, t.avisos.single())
        assertFalse(vaciado)
    }

    @Test
    fun un_nombre_vacio_no_se_pide() = runTest {
        val t = Turnos()
        val p = panel(t)
        assertFalse(p.puedeAgregar("   "))
        assertTrue(p.puedeAgregar("Cardiología"))
        p.agregar("  ") {}
        runCurrent()
        assertTrue(t.altas.isEmpty() && t.avisos.isEmpty())
    }

    @Test
    fun el_duplicado_de_turnos_avisa_con_su_nombre_y_actualiza_la_lista() = runTest {
        val t = Turnos().apply {
            alta = {
                throw TobbException(409, "duplicado", "x", cuerpo = buildJsonObject {
                    put("especialidad", buildJsonObject { put("id", 9); put("nombre", "Clínica Médica"); put("activo", 1) })
                })
            }
        }
        var vaciado = false
        panel(t).agregar("clinica medica") { vaciado = true }
        runCurrent()
        assertEquals("Ya existe la especialidad «Clínica Médica» en turnos" to true, t.avisos.single())
        assertEquals(1, t.actualizaciones)
        assertFalse(vaciado, "deja escrito el nombre")
    }

    @Test
    fun sin_conexion_o_sin_el_pedido_avisa_y_deja_el_nombre() = runTest {
        for ((e, texto) in listOf(
            TobbException(0, "red", "x") to "Sin conexión: la especialidad no se creó",
            TobbException(404, null, "Not Found") to "Este turnos todavía no permite cambiar especialidades desde la app",
        )) {
            val t = Turnos().apply { alta = { throw e } }
            var vaciado = false
            panel(t).agregar("Cardiología") { vaciado = true }
            runCurrent()
            assertEquals(texto to true, t.avisos.single())
            assertFalse(vaciado)
            assertEquals(0, t.actualizaciones)
        }
    }

    @Test
    fun mientras_se_agrega_no_se_pide_otra_vez() = runTest {
        val espera = CompletableDeferred<Unit>()
        val t = Turnos().apply { alta = { espera.await(); AltaDeEspecialidad(false, EspecialidadTurnos(TobbIds.especialidad(23), it)) } }
        val p = panel(t)
        p.agregar("Cardiología") {}
        runCurrent()
        p.agregar("Cardiología") {}
        runCurrent()
        assertEquals(1, t.altas.size)
        espera.complete(Unit)
        runCurrent()
        assertFalse(p.agregando.value)
    }

    // ---------- Desactivar / activar (RF-24 a RF-30) ----------

    @Test
    fun desactivar_pide_confirmacion_con_la_cantidad_de_turnos_y_cancelar_no_hace_nada() = runTest {
        val t = Turnos().apply { medicosTurnos = mapOf(TobbIds.especialidad(1) to 19); medicosLocales = 3 }
        val p = panel(t)
        p.pedirCambio(FilaDelCatalogo(TobbIds.especialidad(1), "Pediatría", activo = true, estado = "Activa"))
        runCurrent()
        assertEquals(
            Confirmacion(TobbIds.especialidad(1), "Pediatría",
                "Los pacientes no van a poder elegir «Pediatría» para pedir turno y no se va a poder asignar a médicos nuevos. " +
                    "Los médicos activos que ya la tienen (19, según turnos) no cambian."),
            p.confirmacion.value,
        )
        assertTrue(t.cambios.isEmpty(), "antes de confirmar no se pide nada")
        p.cancelar()
        assertNull(p.confirmacion.value)
        assertTrue(t.cambios.isEmpty())
    }

    @Test
    fun sin_la_cantidad_de_turnos_usa_la_del_dispositivo() = runTest {
        val t = Turnos().apply { medicosLocales = 2 }
        val p = panel(t)
        p.pedirCambio(FilaDelCatalogo(TobbIds.especialidad(1), "Pediatría", true, "Activa"))
        runCurrent()
        assertTrue(p.confirmacion.value!!.texto.contains("(2, según este dispositivo)"))
    }

    @Test
    fun confirmar_desactiva_en_turnos_y_avisa_el_estado_que_devolvio() = runTest {
        // Otro administrador la reactivó: turnos devuelve activa.
        val t = Turnos().apply { cambio = { id, _ -> EspecialidadTurnos(id, "Pediatría", activo = true) } }
        val p = panel(t)
        p.pedirCambio(FilaDelCatalogo(TobbIds.especialidad(1), "Pediatría", true, "Activa"))
        runCurrent()
        p.confirmar()
        assertNull(p.confirmacion.value)
        assertEquals(setOf(TobbIds.especialidad(1)), p.enCurso.value)
        runCurrent()
        assertEquals(listOf(TobbIds.especialidad(1) to false), t.cambios)
        assertEquals("Especialidad «Pediatría» activada en turnos" to false, t.avisos.single())
        assertTrue(p.enCurso.value.isEmpty())
    }

    @Test
    fun activar_va_directo_sin_confirmacion() = runTest {
        val t = Turnos()
        val p = panel(t)
        p.pedirCambio(FilaDelCatalogo(TobbIds.especialidad(7), "Odontología", false, "Inactiva"))
        runCurrent()
        assertNull(p.confirmacion.value)
        assertEquals(listOf(TobbIds.especialidad(7) to true), t.cambios)
    }

    @Test
    fun mientras_una_fila_esta_en_curso_no_se_pide_otra_vez() = runTest {
        val espera = CompletableDeferred<Unit>()
        val t = Turnos().apply { cambio = { id, a -> espera.await(); EspecialidadTurnos(id, "Odontología", activo = a) } }
        val p = panel(t)
        val fila = FilaDelCatalogo(TobbIds.especialidad(7), "Odontología", false, "Inactiva")
        p.pedirCambio(fila); runCurrent()
        p.pedirCambio(fila); runCurrent()
        assertEquals(1, t.cambios.size)
        espera.complete(Unit); runCurrent()
        assertTrue(p.enCurso.value.isEmpty())
    }

    @Test
    fun si_ya_no_existe_avisa_y_actualiza_y_un_error_solo_avisa() = runTest {
        val t = Turnos().apply { cambio = { _, _ -> throw TobbException(404, "especialidad_no_encontrada", "x") } }
        val p = panel(t)
        p.pedirCambio(FilaDelCatalogo(TobbIds.especialidad(7), "Odontología", false, "Inactiva")); runCurrent()
        assertEquals("La especialidad «Odontología» ya no existe en turnos" to true, t.avisos.single())
        assertEquals(1, t.actualizaciones)
        t.avisos.clear()
        t.cambio = { _, _ -> throw TobbException(0, "red", "x") }
        p.pedirCambio(FilaDelCatalogo(TobbIds.especialidad(7), "Odontología", false, "Inactiva")); runCurrent()
        assertEquals("Sin conexión: no se cambió la especialidad" to true, t.avisos.single())
        assertEquals(1, t.actualizaciones)
    }

    @Test
    fun el_motivo_de_duplicado_sin_cuerpo_usa_el_nombre_escrito() {
        assertEquals("Clínica", nombreDelCuerpo(TobbException(409, "duplicado", "x", cuerpo = buildJsonObject { put("especialidad", buildJsonObject { put("nombre", JsonPrimitive("Clínica")) }) }), "especialidad"))
        assertNull(nombreDelCuerpo(TobbException(409, "duplicado", "x"), "especialidad"))
    }
}
