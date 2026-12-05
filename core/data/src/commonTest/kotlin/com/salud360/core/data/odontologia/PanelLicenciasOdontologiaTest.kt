package com.salud360.core.data.odontologia

import com.salud360.core.data.network.TobbException
import com.salud360.core.model.auth.Licencia
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Spec 102 (T19, RF-35 a RF-37): la sección «Odontología» del panel de licencias, en memoria. Lee de la web al abrir, guarda en la
 * web y muestra lo que quedó; un error se avisa y no se muestra el cambio; a un médico sin vínculo no se le carga nada. Tiempo
 * virtual.
 */
class PanelLicenciasOdontologiaTest {
    private val hoy = LocalDate(2026, 11, 21)
    private val lic = Licencia("tobb-m7", fechaExpiracion = "2027-01-31", fechaAviso = "2027-01-01", importe = 1000.0, activo = true)
    private val con = LicenciaOdontologiaDelPanel.ConLicencia("tobb-m7", lic, vencida = false, porVencer = false, filas = 2)
    private val sin = LicenciaOdontologiaDelPanel.SinLicencia("tobb-m8")
    private val noVinculado = LicenciaOdontologiaDelPanel.NoVinculado("tobb-m9", TextosLicenciaOdontologia.DUPLICADO)

    private class Web(var lectura: () -> Result<List<LicenciaOdontologiaDelPanel>>) {
        var lecturas = 0
        val guardadas = mutableListOf<Licencia>()
        var respuesta: (Licencia) -> Result<LicenciaOdontologiaDelPanel.ConLicencia> =
            { Result.success(LicenciaOdontologiaDelPanel.ConLicencia(it.medicoId, it, vencida = false, porVencer = false, filas = 1)) }
        val avisos = mutableListOf<Pair<String, Boolean>>()
    }

    private fun TestScope.panel(web: Web, hayApi: Boolean = true) = PanelLicenciasOdontologia(
        scope = this,
        hayApi = hayApi,
        leer = { web.lecturas++; web.lectura() },
        guardarEnLaWeb = { web.guardadas += it; web.respuesta(it) },
        avisar = { texto, error -> web.avisos += texto to error },
        hoy = { hoy },
    )

    private fun PanelLicenciasOdontologia.filas() = assertIs<EstadoLicenciasOdontologia.Leidas>(estado.value).filas

    @Test
    fun sin_url_de_odontologia_la_seccion_no_existe_y_no_se_pide_nada() = runTest {
        val web = Web { Result.success(listOf(con)) }
        val p = panel(web, hayApi = false)
        p.cargar(); runCurrent()
        assertEquals(EstadoLicenciasOdontologia.Oculta, p.estado.value)
        assertEquals(0, web.lecturas)
        p.guardar(lic); runCurrent()
        assertTrue(web.guardadas.isEmpty())
    }

    @Test
    fun al_abrir_se_lee_de_la_web_con_el_aviso_de_varias_filas_y_los_no_vinculados() = runTest {
        val p = panel(Web { Result.success(listOf(con, sin, noVinculado)) })
        p.cargar()
        assertEquals(EstadoLicenciasOdontologia.Leyendo, p.estado.value)
        runCurrent()
        assertEquals(listOf(con, sin, noVinculado), p.filas())
        assertEquals("Tiene 2 licencias en la web; se usa la primera", (p.filas()[0] as LicenciaOdontologiaDelPanel.ConLicencia).aviso)
    }

    @Test
    fun si_no_se_pudo_leer_se_dice_el_motivo_y_no_se_ve_como_sin_medicos() = runTest {
        val p = panel(Web { Result.failure(TobbException(503, "tobb_caido", "x")) })
        p.cargar(); runCurrent()
        assertEquals(
            EstadoLicenciasOdontologia.NoSePudoLeer("Historia clínica de Odontología: turnosonlinebb no está disponible. Intentá de nuevo en un momento."),
            p.estado.value,
        )
        val vacia = panel(Web { Result.success(emptyList()) })
        vacia.cargar(); runCurrent()
        assertEquals(EstadoLicenciasOdontologia.Leidas(emptyList()), vacia.estado.value)
        assertEquals("Ningún médico tiene la historia clínica de odontología habilitada.", TextosLicenciaOdontologia.SIN_MEDICOS)
    }

    @Test
    fun guardar_deja_lo_que_quedo_en_la_web_y_avisa() = runTest {
        val web = Web { Result.success(listOf(con)) }
        val enLaWeb = lic.copy(fechaExpiracion = "2027-02-28", importe = 1500.5)
        web.respuesta = { Result.success(con.copy(licencia = enLaWeb, filas = 2)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.guardar(lic.copy(fechaExpiracion = "2027-02-28"))
        assertEquals(setOf("tobb-m7"), p.guardando.value)
        runCurrent()
        assertEquals(listOf(lic.copy(fechaExpiracion = "2027-02-28")), web.guardadas)
        assertEquals(enLaWeb, (p.filas().single() as LicenciaOdontologiaDelPanel.ConLicencia).licencia, "lo que devolvió la web")
        assertEquals(listOf("Licencia de odontología guardada" to false), web.avisos)
        assertTrue(p.guardando.value.isEmpty())
    }

    @Test
    fun si_no_llega_avisa_que_no_se_guardo_y_no_muestra_el_cambio() = runTest {
        val web = Web { Result.success(listOf(con)) }
        web.respuesta = { Result.failure(TobbException(0, "red", "sin conexión")) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.guardar(lic.copy(activo = false)); runCurrent()
        assertEquals(listOf(con), p.filas())
        assertEquals(
            listOf("No se pudo guardar la licencia de odontología: Historia clínica de Odontología: sin conexión. Intentá de nuevo en un momento." to true),
            web.avisos,
        )
        assertTrue(p.guardando.value.isEmpty())
    }

    @Test
    fun a_un_medico_sin_vinculo_no_se_le_carga_nada() = runTest {
        val web = Web { Result.success(listOf(noVinculado)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.guardar(Licencia("tobb-m9", "2027-01-31", "2027-01-01")); p.nueva("tobb-m9"); runCurrent()
        assertTrue(web.guardadas.isEmpty())
        assertEquals(listOf(noVinculado), p.filas())
    }

    @Test
    fun el_alta_es_un_anio_con_aviso_el_ultimo_mes_y_solo_sin_fila() = runTest {
        val web = Web { Result.success(listOf(con, sin)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.nueva("tobb-m8"); runCurrent()
        assertEquals(listOf(Licencia("tobb-m8", "2027-11-21", "2027-10-21", importe = 0.0, activo = true)), web.guardadas)
        assertEquals(listOf("Licencia de odontología cargada" to false), web.avisos)
        assertIs<LicenciaOdontologiaDelPanel.ConLicencia>(p.filas()[1])
        // Con licencia no hay alta (se edita): nunca una segunda fila.
        p.nueva("tobb-m7"); runCurrent()
        assertEquals(1, web.guardadas.size)
    }

    @Test
    fun un_cambio_mientras_se_guarda_sale_despues_y_nunca_dos_pedidos_cruzados() = runTest {
        val web = Web { Result.success(listOf(con)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        // Tres cambios seguidos: sale el primero y, cuando contesta, solo el último (los del medio se pisan).
        p.guardar(lic.copy(activo = false)); p.guardar(lic.copy(importe = 5.0)); p.guardar(lic.copy(importe = 7.0))
        runCurrent()
        assertEquals(listOf(lic.copy(activo = false), lic.copy(importe = 7.0)), web.guardadas)
        assertEquals(lic.copy(importe = 7.0), (p.filas().single() as LicenciaOdontologiaDelPanel.ConLicencia).licencia)
        assertTrue(p.guardando.value.isEmpty())
    }

    @Test
    fun renovar_suma_un_mes_y_con_fecha_invalida_no_guarda() = runTest {
        val web = Web { Result.success(listOf(con)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.renovar(lic); runCurrent()
        assertEquals(lic.copy(fechaExpiracion = "2027-02-28", fechaAviso = "2027-02-01"), web.guardadas.single())
        assertEquals("Licencia de odontología renovada" to false, web.avisos.last())
        p.renovar(lic.copy(fechaExpiracion = "x")); runCurrent()
        assertEquals(1, web.guardadas.size)
        assertEquals("La licencia tiene una fecha inválida; corregila antes de renovar" to true, web.avisos.last())
    }

    @Test
    fun el_importe_se_guarda_al_dejar_de_tipear_y_si_no_cambio_no_guarda() = runTest {
        val web = Web { Result.success(listOf(con)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.guardarImporte("tobb-m7", 15.0); advanceTimeBy(300)
        p.guardarImporte("tobb-m7", 1500.0); advanceTimeBy(799); runCurrent()
        assertTrue(web.guardadas.isEmpty())
        advanceTimeBy(2); runCurrent()
        assertEquals(listOf(lic.copy(importe = 1500.0)), web.guardadas)
        p.guardarImporte("tobb-m7", 1500.0); advanceTimeBy(1000); runCurrent()
        assertEquals(1, web.guardadas.size, "ya es ese importe")
    }

    // ---------- Spec 008 (T12, RF-30): renovar una vencida la deja activa con lo que contesta la web ----------

    @Test
    fun renovar_una_vencida_a_futuro_queda_activa_con_la_respuesta_de_la_web() = runTest {
        val vencida = lic.copy(fechaExpiracion = "2026-10-31", fechaAviso = "2026-10-01", activo = false)
        val web = Web { Result.success(listOf(con.copy(licencia = vencida, vencida = true))) }
        // La web (RF-30) reactiva al recibir un vencimiento posterior a hoy distinto del anterior.
        web.respuesta = { Result.success(LicenciaOdontologiaDelPanel.ConLicencia(it.medicoId, it.copy(activo = true), vencida = false, porVencer = false, filas = 2)) }
        val p = panel(web)
        p.cargar(); runCurrent()
        p.guardar(vencida.copy(fechaExpiracion = "2027-10-31", fechaAviso = "2027-10-01")); runCurrent()
        assertEquals(false, web.guardadas.single().activo, "la app manda lo que hay; reactivar es de la web")
        val quedo = p.filas().single() as LicenciaOdontologiaDelPanel.ConLicencia
        assertEquals(true to false, quedo.licencia.activo to quedo.vencida)
        assertEquals("2027-10-31", quedo.licencia.fechaExpiracion)
    }
}
