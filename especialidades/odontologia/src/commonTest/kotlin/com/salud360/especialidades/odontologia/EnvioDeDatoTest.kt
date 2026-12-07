package com.salud360.especialidades.odontologia

import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Spec 104 (T22, RF-30, RF-40): el envío de la alerta o el odontograma en pantalla, del que salen sus acciones. */
class EnvioDeDatoTest {
    @Test
    fun la_alerta_y_el_odontograma_toman_el_dato_de_su_envio_vigente() {
        val envios = listOf(
            EnvioOdontologia("k1", AccionOdontologia.ALERTA, "p1", "odw-alerta-7", "odw-c42", orden = 1, estado = EstadoEnvioOdontologia.Descartado),
            EnvioOdontologia("k2", AccionOdontologia.ODONTOGRAMA, "p1", "odw-odontograma-7", "odw-c42", orden = 2, estado = EstadoEnvioOdontologia.Conflicto("v")),
        )
        assertNull(datoDeLaAccion(envios, AccionOdontologia.ALERTA), "lo descartado ya no tapa lo de la web")
        assertEquals("odw-odontograma-7", datoDeLaAccion(envios, AccionOdontologia.ODONTOGRAMA))
    }
}
