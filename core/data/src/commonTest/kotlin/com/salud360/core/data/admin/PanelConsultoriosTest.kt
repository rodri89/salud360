package com.salud360.core.data.admin

import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.AltaDeConsultorio
import com.salud360.core.data.repos.CantidadesDeConsultorio
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 007 (T9b, RF-34 a RF-44): la pestaña «Consultorios». Alta con Nombre, Dirección y Teléfono (válidos antes de pedir),
 * duplicado local, creado o reactivado con los datos de antes, «Desactivar» con confirmación (secretarias, médicos y
 * origen), `con_turnos` con la cantidad, en curso sin doble toque. Tiempo virtual; datos inventados.
 */
class PanelConsultoriosTest {
    private val c3 = Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001")

    private class Turnos {
        var elegibles = listOf(Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001"))
        var alta: suspend (String, String, String) -> AltaDeConsultorio = { n, d, t -> AltaDeConsultorio(false, Consultorio(TobbIds.consultorio(16), n.trim(), d, t)) }
        var cambio: suspend (Id, Boolean) -> Consultorio = { id, a -> Consultorio(id, "Dique Inventado 433", "Bulevar Inventado 505", "0000001", activo = a) }
        var cantidades = mapOf<Id, CantidadesDeConsultorio>()
        var locales = 0 to 0
        val altas = mutableListOf<Triple<String, String, String>>()
        val cambios = mutableListOf<Pair<Id, Boolean>>()
        var actualizaciones = 0
        val avisos = mutableListOf<Pair<String, Boolean>>()
    }

    private fun TestScope.panel(t: Turnos) = PanelConsultorios(
        scope = this,
        elegibles = { t.elegibles },
        crear = { n, d, tel -> t.altas += Triple(n, d, tel); t.alta(n, d, tel) },
        cambiarActivo = { id, a -> t.cambios += id to a; t.cambio(id, a) },
        cantidadesSegunTurnos = { t.cantidades },
        localesDe = { t.locales },
        actualizar = { t.actualizaciones++ },
        avisar = { texto, error -> t.avisos += texto to error },
    )

    @Test
    fun solo_se_puede_agregar_con_los_tres_campos_y_un_telefono_valido() = runTest {
        val p = panel(Turnos())
        assertTrue(p.puedeAgregar("Centro", "Calle Inventada 1", "291 455-0000"))
        assertFalse(p.puedeAgregar("", "Calle Inventada 1", "1"))
        assertFalse(p.puedeAgregar("Centro", " ", "1"))
        assertFalse(p.puedeAgregar("Centro", "Calle Inventada 1", ""))
        assertFalse(p.puedeAgregar("Centro", "Calle Inventada 1", "291-ABC"))
        assertEquals("El teléfono tiene que tener solo números", p.avisoDelTelefono("291-ABC"))
        assertNull(p.avisoDelTelefono(""))
    }

    @Test
    fun agregar_pide_a_turnos_avisa_y_vacia_solo_si_salio() = runTest {
        val t = Turnos()
        var vaciado = false
        panel(t).agregar("Centro", "Calle Inventada 123", "(0291) 455-0000") { vaciado = true }
        runCurrent()
        assertEquals(listOf(Triple("Centro", "Calle Inventada 123", "(0291) 455-0000")), t.altas)
        assertEquals("Consultorio «Centro» agregado en turnos" to false, t.avisos.single())
        assertTrue(vaciado)
    }

    @Test
    fun la_reactivacion_avisa_que_quedaron_los_datos_de_antes() = runTest {
        val t = Turnos().apply { alta = { _, _, _ -> AltaDeConsultorio(true, Consultorio(TobbIds.consultorio(4), "Rincón Inventado 615", "Rincón Inventado 615", "0000003")) } }
        panel(t).agregar("rincon inventado 615", "Otra", "999") {}
        runCurrent()
        assertEquals("Se reactivó el consultorio «Rincón Inventado 615» en turnos, con la dirección y el teléfono que tenía" to false, t.avisos.single())
    }

    @Test
    fun un_activo_vigente_con_el_mismo_nombre_no_se_pide_y_datos_invalidos_tampoco() = runTest {
        val t = Turnos()
        val p = panel(t)
        var vaciado = false
        p.agregar(" DIQUE INVENTADO 433 ", "Otra", "1") { vaciado = true }
        runCurrent()
        assertEquals("Ya existe el consultorio «Dique Inventado 433»" to true, t.avisos.single())
        p.agregar("Centro", "Calle Inventada 1", "291-ABC") { vaciado = true }
        runCurrent()
        assertTrue(t.altas.isEmpty())
        assertFalse(vaciado)
    }

    @Test
    fun el_duplicado_de_turnos_avisa_y_actualiza_y_otro_error_solo_avisa() = runTest {
        val t = Turnos().apply {
            alta = { _, _, _ -> throw TobbException(409, "duplicado", "x", cuerpo = buildJsonObject { put("consultorio", buildJsonObject { put("nombre", "Centro Médico") }) }) }
        }
        val p = panel(t)
        var vaciado = false
        p.agregar("centro medico", "Calle Inventada 1", "1") { vaciado = true }
        runCurrent()
        assertEquals("Ya existe el consultorio «Centro Médico» en turnos" to true, t.avisos.single())
        assertEquals(1, t.actualizaciones)
        assertFalse(vaciado)
        t.avisos.clear()
        t.alta = { _, _, _ -> throw TobbException(0, "red", "x") }
        p.agregar("Centro", "Calle Inventada 1", "1") { vaciado = true }
        runCurrent()
        assertEquals("Sin conexión: el consultorio no se creó" to true, t.avisos.single())
        assertEquals(1, t.actualizaciones)
    }

    @Test
    fun desactivar_pide_confirmacion_con_secretarias_medicos_y_su_origen() = runTest {
        val t = Turnos().apply { cantidades = mapOf(c3.id to CantidadesDeConsultorio(4, 2, 0)); locales = 9 to 9 }
        val p = panel(t)
        p.pedirCambio(c3)
        runCurrent()
        assertEquals(
            "Los pacientes no van a poder elegir «Dique Inventado 433» para pedir turno y no se va a poder asignar a médicos nuevos. " +
                "Las secretarias vinculadas (2) dejan de verlo. Los médicos que atienden ahí (4) y sus turnos no cambian. (según turnos)",
            p.confirmacion.value?.texto,
        )
        assertTrue(t.cambios.isEmpty())
        p.cancelar()
        assertNull(p.confirmacion.value)
    }

    @Test
    fun sin_las_cantidades_de_turnos_usa_las_del_dispositivo() = runTest {
        val t = Turnos().apply { locales = 1 to 3 }
        val p = panel(t)
        p.pedirCambio(c3)
        runCurrent()
        assertTrue(p.confirmacion.value!!.texto.endsWith("Las secretarias vinculadas (1) dejan de verlo. Los médicos que atienden ahí (3) y sus turnos no cambian. (según este dispositivo)"))
    }

    @Test
    fun confirmar_desactiva_y_avisa_el_estado_que_devolvio_turnos() = runTest {
        val t = Turnos().apply { cambio = { id, _ -> Consultorio(id, "Dique Inventado 433", activo = false) } }
        val p = panel(t)
        p.pedirCambio(c3); runCurrent()
        p.confirmar()
        assertEquals(setOf(c3.id), p.enCurso.value)
        runCurrent()
        assertEquals(listOf(c3.id to false), t.cambios)
        assertEquals("Consultorio «Dique Inventado 433» desactivado en turnos" to false, t.avisos.single())
        assertTrue(p.enCurso.value.isEmpty())
    }

    @Test
    fun con_turnos_por_delante_avisa_la_cantidad_y_no_cambia() = runTest {
        val t = Turnos().apply {
            cambio = { _, _ -> throw TobbException(409, "con_turnos", "x", cuerpo = buildJsonObject { put("turnos_por_delante", 2) }) }
        }
        val p = panel(t)
        p.pedirCambio(c3); runCurrent()
        p.confirmar(); runCurrent()
        assertEquals("«Dique Inventado 433» tiene 2 turnos por delante: no se puede desactivar hasta que no tenga turnos pendientes" to true, t.avisos.single())
    }

    @Test
    fun activar_va_directo_y_si_ya_no_existe_avisa_y_actualiza() = runTest {
        val t = Turnos().apply { cambio = { _, _ -> throw TobbException(404, "consultorio_no_encontrado", "x") } }
        val p = panel(t)
        p.pedirCambio(c3.copy(activo = false)); runCurrent()
        assertNull(p.confirmacion.value)
        assertEquals(listOf(c3.id to true), t.cambios)
        assertEquals("El consultorio «Dique Inventado 433» ya no existe en turnos" to true, t.avisos.single())
        assertEquals(1, t.actualizaciones)
    }

    @Test
    fun mientras_se_agrega_o_una_fila_esta_en_curso_no_se_pide_otra_vez() = runTest {
        val espera = CompletableDeferred<Unit>()
        val t = Turnos().apply {
            alta = { n, d, tel -> espera.await(); AltaDeConsultorio(false, Consultorio(TobbIds.consultorio(16), n, d, tel)) }
            cambio = { id, a -> espera.await(); Consultorio(id, "Dique Inventado 433", activo = a) }
        }
        val p = panel(t)
        p.agregar("Centro", "Calle Inventada 1", "1") {}; runCurrent()
        p.agregar("Centro", "Calle Inventada 1", "1") {}; runCurrent()
        p.pedirCambio(c3.copy(activo = false)); runCurrent()
        p.pedirCambio(c3.copy(activo = false)); runCurrent()
        assertEquals(1, t.altas.size)
        assertEquals(1, t.cambios.size)
        assertFalse(p.puedeAgregar("Otro", "Calle Inventada 2", "2"), "con un alta en curso el botón queda quieto")
        espera.complete(Unit); runCurrent()
        assertFalse(p.agregando.value)
        assertTrue(p.enCurso.value.isEmpty())
    }
}
