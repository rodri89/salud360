package com.salud360.core.data.repos

import com.salud360.core.data.hcgeneral.CabeceraDeConsulta
import com.salud360.core.data.hcgeneral.EstadoDeLaConsulta
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.model.hc.CausaDeRechazo
import com.salud360.core.model.hc.CausaEnEspera
import com.salud360.core.model.hc.EstadoEnvio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El botón «Guardar» al final de la consulta (todas las HC): cuándo se ve y qué dice el aviso según cómo quedó el envío. Puro. */
class GuardarConsultaTest {

    @Test
    fun el_boton_se_ve_solo_si_la_consulta_se_edita() {
        assertTrue(muestraBotonGuardar(CabeceraDeConsulta.INDICADOR_DE_GUARDADO))
        assertTrue(muestraBotonGuardar(CabeceraDeConsulta.PENDIENTES_DE_ENVIO), "odontología con la web")
        assertFalse(muestraBotonGuardar(CabeceraDeConsulta.CANDADO), "solo lectura: cerrada, de la web o sin escritura")
    }

    @Test
    fun los_textos_del_aviso() {
        assertEquals("Guardado", ResultadoDeGuardar.GUARDADO.texto)
        assertEquals("Guardado en el dispositivo; se envía cuando haya conexión", ResultadoDeGuardar.PENDIENTE.texto)
        assertEquals("Guardado, pero hay cambios que no se pudieron enviar", ResultadoDeGuardar.CON_RECHAZOS.texto)
    }

    @Test
    fun manda_el_peor_resultado() {
        assertEquals(ResultadoDeGuardar.GUARDADO, peorResultado(emptyList()))
        assertEquals(ResultadoDeGuardar.PENDIENTE, peorResultado(listOf(ResultadoDeGuardar.GUARDADO, ResultadoDeGuardar.PENDIENTE)))
        assertEquals(ResultadoDeGuardar.CON_RECHAZOS, peorResultado(listOf(ResultadoDeGuardar.CON_RECHAZOS, ResultadoDeGuardar.PENDIENTE)))
    }

    @Test
    fun pediatria_queda_pendiente_si_la_consulta_sigue_con_cambios_sin_enviar() {
        assertEquals(ResultadoDeGuardar.GUARDADO, resultadoDelMotorDeSiempre(quedaSinEnviar = false))
        assertEquals(ResultadoDeGuardar.PENDIENTE, resultadoDelMotorDeSiempre(quedaSinEnviar = true))
    }

    private fun estado(envio: EstadoEnvio?) =
        EstadoDeLaConsulta(envio, enviandoElCierre = false, cierreEnviado = false, puedeReabrir = false, puedeAnular = true)

    @Test
    fun la_hc_general_segun_el_estado_de_la_consulta() {
        assertEquals(ResultadoDeGuardar.GUARDADO, resultadoDeLaHcGeneral(null), "sin cola o no propia")
        assertEquals(ResultadoDeGuardar.GUARDADO, resultadoDeLaHcGeneral(estado(null)))
        assertEquals(ResultadoDeGuardar.GUARDADO, resultadoDeLaHcGeneral(estado(EstadoEnvio.Descartado)))
        assertEquals(ResultadoDeGuardar.PENDIENTE, resultadoDeLaHcGeneral(estado(EstadoEnvio.Pendiente)))
        assertEquals(ResultadoDeGuardar.PENDIENTE, resultadoDeLaHcGeneral(estado(EstadoEnvio.EnEspera(CausaEnEspera.entries.first(), "x"))))
        assertEquals(ResultadoDeGuardar.CON_RECHAZOS, resultadoDeLaHcGeneral(estado(EstadoEnvio.NoSePudoEnviar(CausaDeRechazo.entries.first(), "x"))))
    }

    private fun envio(clave: String, estado: EstadoEnvioOdontologia) =
        EnvioOdontologia(clave, AccionOdontologia.ALERTA, "p1", "odw-alerta-7", "odw-c42", orden = 1, estado = estado)

    @Test
    fun odontologia_segun_la_cola_del_paciente() {
        assertEquals(ResultadoDeGuardar.GUARDADO, resultadoDeOdontologia(emptyList()))
        assertEquals(ResultadoDeGuardar.GUARDADO, resultadoDeOdontologia(listOf(envio("k", EstadoEnvioOdontologia.Descartado))))
        assertEquals(ResultadoDeGuardar.PENDIENTE, resultadoDeOdontologia(listOf(envio("k", EstadoEnvioOdontologia.EnEspera("sin conexión", false)))))
        assertEquals(ResultadoDeGuardar.PENDIENTE, resultadoDeOdontologia(listOf(envio("k", EstadoEnvioOdontologia.Pendiente))))
        assertEquals(ResultadoDeGuardar.CON_RECHAZOS, resultadoDeOdontologia(listOf(envio("k", EstadoEnvioOdontologia.Rechazado("x")))))
        assertEquals(
            ResultadoDeGuardar.CON_RECHAZOS,
            resultadoDeOdontologia(listOf(envio("k1", EstadoEnvioOdontologia.Conflicto("v")), envio("k2", EstadoEnvioOdontologia.Pendiente))),
        )
    }
}
